package com.github.sarxos.ha.mqtt;

import static com.github.sarxos.ha.runtime.DeviceRegistry.VALIDATION_PRIORITY;
import static java.util.function.Predicate.not;
import static java.util.stream.Collectors.joining;
import static org.apache.commons.lang3.StringUtils.trim;

import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import org.apache.commons.lang3.Strings;
import org.eclipse.microprofile.reactive.messaging.Channel;
import org.eclipse.microprofile.reactive.messaging.Emitter;
import org.eclipse.microprofile.reactive.messaging.Incoming;
import org.eclipse.microprofile.reactive.messaging.Message;
import org.eclipse.microprofile.reactive.messaging.OnOverflow;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.api.Tick;
import com.github.sarxos.ha.api.TimeService;
import com.github.sarxos.ha.runtime.CommandBuffer;
import com.github.sarxos.ha.runtime.CommandResult;
import com.github.sarxos.ha.runtime.DeviceRegistry;
import com.github.sarxos.ha.runtime.EntityState;
import com.github.sarxos.ha.runtime.HaConfig;
import com.github.sarxos.ha.runtime.Values;
import com.github.sarxos.ha.utils.EntityUtils;

import io.netty.handler.codec.mqtt.MqttQoS;
import io.quarkus.logging.Log;
import io.quarkus.runtime.StartupEvent;
import io.smallrye.common.annotation.Blocking;
import io.smallrye.reactive.messaging.mqtt.ReceivingMqttMessageMetadata;
import io.smallrye.reactive.messaging.mqtt.SendingMqttMessageMetadata;
import jakarta.annotation.Priority;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.ObservesAsync;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import tools.jackson.databind.ObjectMapper;


/**
 * Home Assistant over MQTT: discovery, retained states, availability with last will, commands,
 * announcing again when Home Assistant comes online, and restoring {@code number} values retained
 * by the broker after a restart. The values of one device are restored together, see
 * {@link RestorationCoordinator}.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
public class MqttTransport {

	/**
	 * Source of changes requested over MQTT.
	 */
	public static final String SOURCE = "mqtt";

	static final String ONLINE = "online";
	static final String OFFLINE = "offline";

	private static final String STATE_SUFFIX = "state";
	private static final String COMMAND_SUFFIX = "set";

	/**
	 * How much longer than the restore window the commands wait at most. After that the registry
	 * flushes the buffer, also when the restore did not end, so the commands never wait without
	 * end.
	 */
	private static final Duration BUFFER_MARGIN = Duration.ofSeconds(2);

	/**
	 * Number entities that wait for their retained value from the broker, and the values received
	 * so far.
	 */
	private final RestorationCoordinator restorationCoordinator = new RestorationCoordinator();

	@Inject
	@Channel("ha-out")
	@OnOverflow(
		value = OnOverflow.Strategy.BUFFER,
		bufferSize = 1024)
	Emitter<String> out;

	@Inject
	DeviceRegistry registry;

	@Inject
	Topics topics;

	@Inject
	HaConfig config;

	@Inject
	TimeService time;

	@Inject
	ObjectMapper mapper;

	/**
	 * Announces all entities after the devices are validated. Number entities are not published
	 * yet. They wait for their retained state from the broker until the restore window ends, so a
	 * value set in Home Assistant before a restart is not overwritten with the initial value.
	 *
	 * @param event the startup event
	 */
	void onStart(@Observes @Priority(VALIDATION_PRIORITY + 100) final StartupEvent event) {

		final var numbers = registry
			.entities()
			.stream()
			.filter(EntityUtils::isNumericEntity)
			.toList();
		final var restoreWindow = config
			.mqtt()
			.restoreWindow();

		restorationCoordinator.start(numbers, time.plus(restoreWindow));

		announce();
	}

	/**
	 * Publishes discovery, availability and all states, except values still waiting for restore.
	 */
	void announce() {

		final var entities = registry.entities();

		entities.forEach(this::publishDiscovery);

		publish(topics.availability(), ONLINE);

		entities
			.stream()
			.filter(not(this::isEntityBeingRestored))
			.forEach(this::publishState);

		Log.infof("Announced %s entities to Home Assistant", entities.size());
	}

	/**
	 * Receives commands from Home Assistant, sent to {@code <root>/<device>/<entity>/set} when a
	 * user switches the pump or changes a threshold. The command goes through the same validation
	 * as commands from other transports. A rejected command republishes the current state, so the
	 * Home Assistant UI goes back to the real value instead of keeping the refused one visible.
	 * <p>
	 * Blocking, because executing a command takes the registry lock and runs domain observers.
	 * <p>
	 * Public, because SmallRye Reactive Messaging calls it from a generated class. In dev mode
	 * that class has a different class loader, and it cannot call a package-private method.
	 *
	 * @param payload the value in wire format, for example {@code ON} or {@code 42.5}
	 * @param metadata MQTT metadata with the topic the command was sent to
	 */
	@Blocking
	@Incoming("ha-commands")
	public void onCommand(final String payload, final ReceivingMqttMessageMetadata metadata) {
		topics
			.parse(metadata.getTopic(), COMMAND_SUFFIX)
			.ifPresent(executeCommand(payload));
	}

	/**
	 * Receives the Home Assistant status from {@code <discovery>/status}. Home Assistant publishes
	 * {@code online} every time it starts. It may have lost discovered entities and states in the
	 * meantime, so all entities are announced again. Other values, such as {@code offline}, are
	 * ignored.
	 * <p>
	 * Blocking, because announcing publishes many messages and reads the registry.
	 * <p>
	 * Public, because SmallRye Reactive Messaging calls it from a generated class. In dev mode
	 * that class has a different class loader, and it cannot call a package-private method.
	 *
	 * @param payload the status, {@code online} or {@code offline}
	 */
	@Blocking
	@Incoming("ha-status")
	public void onHomeAssistantStatus(final String payload) {
		if (isOnlineMessage(payload)) {
			Log.info("Home Assistant is online, announcing again");
			announce();
		}
	}

	/**
	 * Receives retained states from {@code <root>/+/+/state}. The broker delivers them right after
	 * subscription, which happens at start. Number entities take their value from here, so that
	 * thresholds set in Home Assistant survive a restart of the application. The values of a
	 * device are collected, and restored together when the last one comes. From the first value
	 * of a device until the restore, the commands of the device wait in a {@link CommandBuffer}.
	 * Commands that came before the first value take effect at once, and the restore can
	 * overwrite them. This gap is short, because the broker sends the retained values right after
	 * the subscription. Each entity is restored at most once and only within the restore window.
	 * Later messages on these topics are the application's own publications and are ignored.
	 * <p>
	 * Blocking, because restoring the values validates the whole device.
	 * <p>
	 * Public, because SmallRye Reactive Messaging calls it from a generated class. In dev mode
	 * that class has a different class loader, and it cannot call a package-private method.
	 *
	 * @param payload the retained value in wire format
	 * @param metadata MQTT metadata with the state topic
	 */
	@Blocking
	@Incoming("ha-restore")
	public void onRetainedState(final String payload, final ReceivingMqttMessageMetadata metadata) {

		if (!restorationCoordinator.isActive()) {
			return;
		}

		final var found = topics
			.parse(metadata.getTopic(), STATE_SUFFIX)
			.flatMap(registry::find);

		if (found.isEmpty()) {
			return;
		}

		final var state = found.get();

		restorationCoordinator
			.receive(state, payload, this::bufferCommands)
			.ifPresent(this::restore);
	}

	/**
	 * Ends the restore window and publishes the heartbeat. When the window is over, the values
	 * received so far are restored, also for devices that did not get all of them. Number entities
	 * that got no retained value from the broker publish their own value.
	 *
	 * @param tick the tick
	 */
	void onTick(@Observes final Tick tick) {

		if (restorationCoordinator.isOver(tick.at())) {
			endRestoration();
		}

		final var heartbeat = config
			.mqtt()
			.heartbeat();

		// Heartbeat. Publish availability and every state again, so Home Assistant recovers them
		// even when the broker lost its retained messages or a publication was dropped.

		if (tick.every(heartbeat)) {

			publish(topics.availability(), ONLINE);

			registry
				.entities()
				.stream()
				.filter(not(this::isEntityBeingRestored))
				.forEach(this::publishState);
		}
	}

	/**
	 * Publishes every effective change of an entity as its retained state. Asynchronous, so a slow
	 * broker never delays the domain rules that caused the change.
	 *
	 * @param change the change
	 */
	void onChanged(@ObservesAsync final Changed<?> change) {

		final var address = change.address();

		registry
			.find(address)
			.ifPresent(this::publishChanged);
	}

	private Consumer<EntityAddress> executeCommand(final String payload) {
		return address -> execute(address, payload);
	}

	/**
	 * Ends the restoration when the restore window is over, so no more retained values come.
	 * <p>
	 * A device that got at least one value is restored with the values it got.
	 * {@link #restore(PendingDevice)} assigns the values of the device together, flushes the
	 * commands that waited in the buffer of the device, and then publishes all states of the
	 * device, also of the entities that got no value.
	 * <p>
	 * A device that got no value at all, for example on the first start or a device new in this
	 * version, keeps its initial values. It has no command buffer, because the buffer starts with
	 * the first value. {@link #publishState} puts its initial values on the broker, so they are
	 * retained for the next restart.
	 */
	private void endRestoration() {

		final var devices = restorationCoordinator.drain();

		devices
			.stream()
			.filter(PendingDevice::hasValues)
			.forEach(this::restore);
		devices
			.stream()
			.filter(not(PendingDevice::hasValues))
			.map(PendingDevice::awaiting)
			.flatMap(Set::stream)
			.forEach(this::publishState);
	}

	private void execute(final EntityAddress address, final String payload) {

		final var result = registry.command(address, payload, SOURCE);

		if (result instanceof CommandResult.Rejected) {
			// Tell Home Assistant the value did not change, so its UI goes back to it.
			registry
				.find(address)
				.ifPresent(this::publishState);
		}
	}

	/**
	 * Starts the restoration protocol of the device, when it has not started yet.
	 * The protocol starts when the broker sends the first retained value of the device. From then
	 * on, all commands of the device from all transports (MQTT, WebSocket, Dev UI and others) are
	 * buffered in a {@link CommandBuffer}, until the protocol completes. When it completes, the
	 * buffered commands are applied in the same order they were received, on top of the restored
	 * values. The buffer has a timeout a bit longer than the restore window, so it is flushed also
	 * when the protocol does not complete.
	 * <p>
	 * Called by {@link RestorationCoordinator#receive} under its lock, so the restore window
	 * cannot end between the start of the buffer and the receive of the value. Thus a buffer is
	 * never started for a device that the window end already took, and that nobody would close.
	 */
	private void bufferCommands(final String deviceId) {

		final var timeout = config
			.mqtt()
			.restoreWindow()
			.plus(BUFFER_MARGIN);

		registry.bufferCommands(deviceId, timeout);
	}

	/**
	 * Restores the values of one device, then flushes the commands that waited in its buffer.
	 * When the device rejects the values, it keeps its initial values. This happens when a new
	 * version of the device has other rules or other entities than the version that published the
	 * values. At the end all states of the device are published, so Home Assistant and the broker
	 * get the values the device really uses, also after rejected commands from the buffer.
	 * <p>
	 * A restore that fails with an exception, for example because a validation method of the
	 * device throws, is logged, and the device keeps its initial values. The exception does not
	 * go further, so the other devices are still restored at the end of the restore window, and
	 * the channel of the retained values keeps working.
	 */
	private void restore(final PendingDevice device) {

		final var deviceId = device.deviceId();
		final var values = device.values();

		// Null when the device has no buffer - try-with-resources then closes nothing. The buffer
		// is closed before the catch block runs, so the commands take effect also after a failure.

		try (final var buffer = registry.findCommandBuffer(deviceId)) {
			restoreValues(deviceId, values);
		} catch (final RuntimeException e) {
			Log.errorf(e, """
				Values of device %s retained by the broker could not be restored, so the device \
				keeps its initial values. Values - %s""", deviceId, toLogFormat(values));
		}

		registry
			.entities(deviceId)
			.forEach(this::publishState);
	}

	private void restoreValues(final String deviceId, final Map<EntityState<?>, String> values) {

		final var description = toLogFormat(values);
		final var result = registry.restore(values);

		if (result instanceof CommandResult.Rejected rejected) {

			final var reason = rejected.reason();

			Log.warnf("""
				Values of device %s retained by the broker were rejected, so the device keeps its \
				initial values. Values - %s. Reason - %s""", deviceId, description, reason);

		} else {
			Log.infof("Restored values of device %s from the broker - %s", deviceId, description);
		}
	}

	/**
	 * Publishes a change, except for an entity that waits for its retained value. Its state on
	 * the broker is the value to restore, and it must not be overwritten before the restore.
	 */
	private void publishChanged(final EntityState<?> state) {
		// Do not publish if entity is being restored.

		if (isEntityBeingRestored(state)) {
			return;
		}

		publishState(state);
	}

	private void publishDiscovery(final EntityState<?> state) {

		final var descriptor = state.descriptor();
		final var payload = Discovery.payload(descriptor, topics);
		final var json = mapper.writeValueAsString(payload);

		publish(topics.discovery(descriptor), json);
	}

	private void publishState(final EntityState<?> state) {

		final var value = Values.format(state.get());

		if (value != null) {
			publish(topics.state(state.address()), value);
		}
	}

	private void publish(final String topic, final String payload) {

		final var metadata = new SendingMqttMessageMetadata(topic, MqttQoS.AT_LEAST_ONCE, true);
		final var message = Message
			.of(payload)
			.addMetadata(metadata);

		Log.debugf("MQTT > %s %s", topic, payload);

		try {
			out.send(message);
		} catch (final RuntimeException e) {
			// A full buffer (broker away for long) must never break the control loop that called
			// us.
			Log.debugf("MQTT message to %s dropped: %s", topic, e.getMessage());
		}
	}

	private boolean isEntityBeingRestored(final EntityState<?> state) {
		return restorationCoordinator.isPending(state);
	}

	/**
	 * Describes values for a log, for example {@code comfort_temperature=24, eco_temperature=22}.
	 */
	private static String toLogFormat(final Map<EntityState<?>, String> values) {
		return values
			.entrySet()
			.stream()
			.map(MqttTransport::toLogFormat)
			.collect(joining(", "));
	}

	/**
	 * Describes one value for a log, for example {@code eco_temperature=22}.
	 */
	private static String toLogFormat(final Map.Entry<EntityState<?>, String> entry) {

		final var id = entry
			.getKey()
			.id();
		final var value = entry.getValue();

		return id + "=" + value;
	}

	private static boolean isOnlineMessage(final String payload) {
		return Strings.CI.equals(trim(payload), ONLINE);
	}
}
