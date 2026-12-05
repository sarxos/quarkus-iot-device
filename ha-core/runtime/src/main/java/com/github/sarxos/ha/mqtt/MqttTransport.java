package com.github.sarxos.ha.mqtt;

import static com.github.sarxos.ha.runtime.DeviceRegistry.VALIDATION_PRIORITY;
import static org.apache.commons.lang3.StringUtils.trim;

import java.time.Instant;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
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
 * by the broker after a restart.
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
	 * Number entities waiting for their retained value from the broker.
	 */
	private final Set<EntityState<?>> pendingRestore = ConcurrentHashMap.newKeySet();

	/**
	 * End of the restore window. Until then, retained {@code number} states received from the
	 * broker are applied to entities still in {@link #pendingRestore}. After it, the remaining
	 * entities publish their own initial values. Volatile, because it is written by the startup
	 * thread and read by the threads delivering MQTT messages and ticks.
	 */
	private volatile Instant restoreDeadline = Instant.MIN;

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

		pendingRestore.addAll(numbers);
		restoreDeadline = time.plus(restoreWindow);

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
			.filter(this::isNotPendingRestore)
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
	 * thresholds set in Home Assistant survive a restart of the application. Each entity is
	 * restored at most once and only within the restore window. Later messages on these topics are
	 * the application's own publications and are ignored.
	 * <p>
	 * Blocking, because restoring a value validates the whole device.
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

		if (!isRestoring()) {
			return;
		}

		topics
			.parse(metadata.getTopic(), STATE_SUFFIX)
			.flatMap(registry::find)
			.filter(pendingRestore::remove)
			.ifPresent(restoreValue(payload));
	}

	/**
	 * Ends the restore window and publishes the heartbeat. Number entities that got no retained
	 * value from the broker publish their own value once the window is over.
	 *
	 * @param tick the tick
	 */
	void onTick(@Observes final Tick tick) {

		if (isRestoreOver(tick)) {
			pendingRestore.forEach(this::publishState);
			pendingRestore.clear();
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

	private Consumer<EntityState<?>> restoreValue(final String payload) {
		return state -> restore(state, payload);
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

	private void restore(final EntityState<?> state, final String payload) {

		final var result = registry.restore(state.address(), payload);

		Log.infof("Restored %s=%s from broker: %s", state.id(), payload, result);

		publishState(state);
	}

	private void publishChanged(final EntityState<?> state) {
		pendingRestore.remove(state);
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

	private boolean isNotPendingRestore(final EntityState<?> state) {
		return !pendingRestore.contains(state);
	}

	private boolean isRestoring() {

		if (pendingRestore.isEmpty()) {
			return false;
		}

		final var now = time.now();

		return !now.isAfter(restoreDeadline);
	}

	private boolean isRestoreOver(final Tick tick) {

		if (pendingRestore.isEmpty()) {
			return false;
		}

		final var at = tick.at();

		return !at.isBefore(restoreDeadline);
	}

	private static boolean isOnlineMessage(final String payload) {
		return Strings.CI.equals(trim(payload), ONLINE);
	}
}
