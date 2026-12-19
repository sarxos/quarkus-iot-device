package com.github.sarxos.ha.mqtt;

import static com.github.sarxos.ha.runtime.DeviceRegistry.VALIDATION_PRIORITY;
import static java.util.function.Predicate.not;
import static java.util.stream.Collectors.joining;
import static java.util.stream.Collectors.toSet;
import static org.apache.commons.lang3.StringUtils.EMPTY;
import static org.apache.commons.lang3.StringUtils.isBlank;
import static org.apache.commons.lang3.StringUtils.trim;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

import org.apache.commons.lang3.Strings;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.eclipse.microprofile.reactive.messaging.Channel;
import org.eclipse.microprofile.reactive.messaging.Emitter;
import org.eclipse.microprofile.reactive.messaging.Incoming;
import org.eclipse.microprofile.reactive.messaging.Message;
import org.eclipse.microprofile.reactive.messaging.OnOverflow;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.api.Tick;
import com.github.sarxos.ha.mqtt.OrphanDetector.DiscoveredEntity;
import com.github.sarxos.ha.runtime.CommandResult;
import com.github.sarxos.ha.runtime.DeviceReadyEvent;
import com.github.sarxos.ha.runtime.DeviceRegistry;
import com.github.sarxos.ha.runtime.EntityState;
import com.github.sarxos.ha.runtime.HaConfig;
import com.github.sarxos.ha.runtime.RestoreEndedEvent;
import com.github.sarxos.ha.runtime.Values;
import com.github.sarxos.ha.utils.EntityUtils;

import io.netty.handler.codec.mqtt.MqttQoS;
import io.quarkus.logging.Log;
import io.quarkus.runtime.LaunchMode;
import io.quarkus.runtime.StartupEvent;
import io.smallrye.common.annotation.Blocking;
import io.smallrye.reactive.messaging.mqtt.ReceivingMqttMessageMetadata;
import io.smallrye.reactive.messaging.mqtt.SendingMqttMessageMetadata;
import jakarta.annotation.Priority;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.ObservesAsync;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;


/**
 * Home Assistant over MQTT: discovery, retained states, availability with last will, commands,
 * announcing again when Home Assistant comes online, and restoring {@code number} values retained
 * by the broker after a restart. The registry restores the values, see
 * {@link DeviceRegistry#startRestore}. Entities that are no longer in the code are removed from
 * Home Assistant, see {@link OrphanDetector}.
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
	 * Field of a discovery config with the availability topic, which tells the owner.
	 */
	private static final String AVAILABILITY_TOPIC = "availability_topic";

	/**
	 * Field of a discovery config with the state topic.
	 */
	private static final String STATE_TOPIC = "state_topic";

	/**
	 * Shortest time between two WARN logs about messages that were not delivered.
	 */
	private static final long WARN_INTERVAL_NANOS = Duration
		.ofMinutes(1)
		.toNanos();

	/**
	 * Retained discovery configs of the application, received at start, also before the startup
	 * event, to find the entities that are no longer in the code.
	 */
	private final OrphanDetector orphanDetector = new OrphanDetector();

	/**
	 * Messages that were not delivered since the last WARN or the last delivered message.
	 */
	private final AtomicLong undelivered = new AtomicLong();

	/**
	 * Time of the last WARN about messages that were not delivered, from {@link System#nanoTime()}.
	 * It starts one interval in the past, so the first failure is logged at WARN.
	 */
	private final AtomicLong lastWarnAt = new AtomicLong(System.nanoTime() - WARN_INTERVAL_NANOS);

	/**
	 * True after a WARN about messages that were not delivered, until a message is delivered. Then
	 * an INFO tells that the messages go again.
	 */
	private final AtomicBoolean isWarned = new AtomicBoolean();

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
	ObjectMapper mapper;

	/**
	 * Starts the restore of number entities and announces all entities, after the devices are
	 * validated. Number entities are not published yet. They wait for their retained state from the
	 * broker until their device is ready, so a value set in Home Assistant before a restart is not
	 * overwritten with the initial value.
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

		// Only a tick ends the restore window. In tests the test kit fires the ticks itself.

		if (isTicking()) {
			registry.startRestore(numbers, restoreWindow);
		} else {
			Log.warn("""
				Ticks are disabled, so the restore window never ends. Values are not restored from \
				the broker, and entities that are no longer in the code are not removed from Home \
				Assistant. Set ha.tick.enabled to true.""");
			registry.skipRestore();
			orphanDetector.cancel();
		}

		announce();
	}

	private boolean isTicking() {

		final var isTickEnabled = config
			.tick()
			.enabled();

		return isTickEnabled || LaunchMode.current() == LaunchMode.TEST;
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
			.filter(not(registry::isHolding))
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
	 * Public, because SmallRye Reactive Messaging calls it from a generated class. In dev mode that
	 * class has a different class loader, and it cannot call a package-private method.
	 *
	 * @param payload the value in wire format, for example {@code ON} or {@code 42.5}
	 * @param metadata MQTT metadata with the topic the command was sent to
	 */
	@Blocking
	@Incoming("ha-commands")
	public void onCommand(final String payload, final ReceivingMqttMessageMetadata metadata) {

		final var topic = metadata.getTopic();

		topics
			.parse(topic, COMMAND_SUFFIX)
			.ifPresent(execute(payload));
	}

	/**
	 * Receives the Home Assistant status from {@code <discovery>/status}. Home Assistant publishes
	 * {@code online} every time it starts. It may have lost discovered entities and states in the
	 * meantime, so all entities are announced again. Other values, such as {@code offline}, are
	 * ignored.
	 * <p>
	 * Blocking, because announcing publishes many messages and reads the registry.
	 * <p>
	 * Public, because SmallRye Reactive Messaging calls it from a generated class. In dev mode that
	 * class has a different class loader, and it cannot call a package-private method.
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
	 * thresholds set in Home Assistant survive a restart of the application. The registry gives the
	 * value to the device, which restores it, see {@link DeviceRegistry#restoreValue}. A value that
	 * comes before the start, also before the devices exist, waits until the start. Later messages
	 * on these topics are the application's own publications, and the device ignores them.
	 * <p>
	 * Blocking, because restoring the values validates the whole device.
	 * <p>
	 * Public, because SmallRye Reactive Messaging calls it from a generated class. In dev mode that
	 * class has a different class loader, and it cannot call a package-private method.
	 *
	 * @param payload the retained value in wire format
	 * @param metadata MQTT metadata with the state topic
	 */
	@Blocking
	@Incoming("ha-restore")
	public void onRetainedState(final String payload, final ReceivingMqttMessageMetadata metadata) {

		final var topic = metadata.getTopic();

		topics
			.parse(topic, STATE_SUFFIX)
			.ifPresent(address -> registry.restoreValue(address, payload));
	}

	/**
	 * Removes the entities that are no longer in the code, when the restore window is over. The
	 * broker sends the retained configs right after the subscription, so at this time all of them
	 * are collected. If the removal fails, nothing is removed, and the detection does not start
	 * again until the next start.
	 *
	 * @param ended the event
	 */
	void onRestoreEnded(@Observes final RestoreEndedEvent ended) {
		try {
			removeOrphans();
		} catch (final RuntimeException e) {

			// The event comes once, so the cancel only stops the collection of later configs.

			orphanDetector.cancel();

			Log.errorf(e, """
				Some entities that are no longer in the code could not be removed from Home \
				Assistant. They will stay until the next restart.""");
		}
	}

	/**
	 * Publishes the heartbeat.
	 *
	 * @param tick the tick
	 */
	void onTick(@Observes final Tick tick) {

		final var mqttConfig = config.mqtt();
		final var heartbeat = mqttConfig.heartbeat();

		// A tick.every(interval) counts how many ticks fit in the interval, and is true only on the
		// tick that ends a full interval. With a heartbeat of 60s and a tick of 1s, this is every
		// 60th tick.

		if (tick.every(heartbeat)) {

			// On every heartbeat, publish availability and every state again, so Home Assistant
			// recovers them even when the broker lost its retained messages or a publication was
			// dropped.

			publish(topics.availability(), ONLINE);

			registry
				.entities()
				.stream()
				.filter(not(registry::isHolding))
				.forEach(this::publishState);
		}
	}

	/**
	 * Publishes the states of all entities of a device that got ready after the restore. The states
	 * were held back while the device restored, so they are published now, also when they did not
	 * change - for example the initial value of a number that got no retained value, so the broker
	 * retains it for the next restart.
	 *
	 * @param ready the event
	 */
	void onDeviceReady(@Observes final DeviceReadyEvent ready) {
		ready
			.entities()
			.forEach(this::publishState);
	}

	/**
	 * Publishes every effective change of an entity as its retained state. Asynchronous, so a slow
	 * broker never delays the domain rules that caused the change. The observer waits for the
	 * registry lock, so it publishes the value at the end of the transaction, and never a value
	 * that exists only inside it.
	 * <p>
	 * After a restore, a state can go out twice - from {@link #onDeviceReady} and from here. Both
	 * messages have the same retained value, so this is accepted.
	 *
	 * @param change the change
	 */
	void onChanged(@ObservesAsync final Changed<?> change) {

		final var address = change.address();

		registry
			.findEntity(address)
			.ifPresent(this::publishChanged);
	}

	/**
	 * @param payload the command payload
	 * @return A {@link Consumer} that executes command for {@link EntityAddress}
	 */
	private Consumer<EntityAddress> execute(final String payload) {
		return address -> execute(address, payload);
	}

	/**
	 * Receives retained discovery configs from {@code <discovery>/+/+/+/config}. The broker
	 * delivers them right after subscription, which happens at start. The configs of the
	 * application are collected until the restore window ends, to find the entities that are no
	 * longer in the code. A config of another application, a config that is not JSON, or an empty
	 * one of an entity that was already removed, is ignored. After the window, messages are ignored
	 * without parsing - they are own publications, or configs of other integrations.
	 * <p>
	 * Configs that come after the window are not collected. Thus when the connection to the broker
	 * is late, for example the broker starts at the same time, the orphans stay until the next
	 * start. The restore of values has the same limit.
	 * <p>
	 * Blocking, because the payload is parsed. All configs on the broker come here at start.
	 * <p>
	 * Public, because SmallRye Reactive Messaging calls it from a generated class. In dev mode that
	 * class has a different class loader, and it cannot call a package-private method.
	 *
	 * @param payload the discovery config, JSON
	 * @param metadata MQTT metadata with the discovery topic
	 */
	@Blocking
	@Incoming("ha-discovery")
	public void onRetainedDiscovery(
		final String payload,
		final ReceivingMqttMessageMetadata metadata) {

		final var mqttConfig = config.mqtt();
		final var isRemoveOrphans = mqttConfig.removeOrphans();

		if (!isRemoveOrphans || !orphanDetector.isCollecting() || isBlank(payload)) {
			return;
		}

		final var topic = metadata.getTopic();
		final JsonNode json;

		try {
			json = mapper.readTree(payload);
		} catch (final JacksonException e) {
			Log.debugf("Discovery config on %s is not JSON, so it is ignored", topic);
			return;
		}

		final var availability = json
			.path(AVAILABILITY_TOPIC)
			.stringValue(null);

		final var state = json
			.path(STATE_TOPIC)
			.stringValue(null);

		final var entity = new DiscoveredEntity(topic, availability, state);

		if (entity.isOwnedBy(topics.availability())) {
			orphanDetector.collect(entity);
		}
	}

	/**
	 * Removes from Home Assistant the entities that are no longer in the code, when the restore
	 * window is over. Each orphan gets an empty retained config, so Home Assistant removes the
	 * entity, and an empty retained state, so the broker forgets its last value. The state is not
	 * cleared when an entity in the code uses the same state topic. This happens when an entity
	 * changed its type - the old config is under the old component, but the state topic is the
	 * same.
	 */
	private void removeOrphans() {

		final var entities = registry.entities();
		final var knownConfigTopics = entities
			.stream()
			.map(EntityState::descriptor)
			.map(topics::discovery)
			.collect(toSet());
		final var knownStateTopics = entities
			.stream()
			.map(EntityState::address)
			.map(topics::state)
			.collect(toSet());
		final var orphans = orphanDetector.drain(knownConfigTopics);

		if (orphans.isEmpty()) {
			return;
		}

		final var orphanTopics = orphans
			.stream()
			.map(DiscoveredEntity::configTopic)
			.collect(joining(", "));

		Log.warnf("""
			Removing entities from Home Assistant, because they are no longer in the code - %s. \
			Set ha.mqtt.remove-orphans to false to keep them.""", orphanTopics);

		for (final var orphan : orphans) {

			final var stateTopic = orphan.stateTopic();

			publish(orphan.configTopic(), EMPTY);

			if (stateTopic != null && !knownStateTopics.contains(stateTopic)) {
				publish(stateTopic, EMPTY);
			}
		}
	}

	private void execute(final EntityAddress address, final String payload) {

		final var result = registry.command(address, payload, SOURCE);

		// If command was rejected, tell Home Assistant the value did not change, so UI rewinds it
		// back to previous value.

		if (result instanceof CommandResult.Rejected) {
			registry
				.findEntity(address)
				.ifPresent(this::publishState);
		}
	}

	/**
	 * Publishes a change, except for an entity that waits for its retained value. Its state on the
	 * broker is the value to restore, and it must not be overwritten before the restore.
	 */
	private void publishChanged(final EntityState<?> state) {

		// Do not publish while entity awaits for its retained values from the broker.

		if (registry.isHolding(state)) {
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

		final var deliverAtLeastOnce = MqttQoS.AT_LEAST_ONCE;
		final var doRetain = true;

		final var metadata = new SendingMqttMessageMetadata(topic, deliverAtLeastOnce, doRetain);
		final var message = Message
			.of(payload, this::onDelivered, e -> onFailed(topic, e))
			.addMetadata(metadata);

		Log.debugf("MQTT > %s %s", topic, payload);

		try {
			out.send(message);
		} catch (final RuntimeException e) {

			// A full buffer (broker away for long) must never break the control loop that
			// called us.

			onFailed(topic, e);
		}
	}

	/**
	 * Called when the broker took a message. After a WARN about failures, logs that the messages
	 * go again.
	 *
	 * @return completed stage
	 */
	private CompletionStage<Void> onDelivered() {

		undelivered.set(0);

		if (isWarned.compareAndSet(true, false)) {
			Log.info("MQTT messages are delivered again");
		}

		return CompletableFuture.completedFuture(null);
	}

	/**
	 * Called when a message was not delivered - the emitter buffer is full, or the connector
	 * rejected the message (nack). The retained state in Home Assistant can be old until the next
	 * heartbeat.
	 * <p>
	 * At most one WARN per minute, with the number of messages that were not delivered since the
	 * last one. Other failures are logged at DEBUG. Thus a broker that is away for long does not
	 * flood the log, and a late nack of an old message after the broker came back does not log a
	 * new WARN.
	 *
	 * @param topic topic of the message
	 * @param e the failure
	 * @return completed stage
	 */
	private CompletionStage<Void> onFailed(final String topic, final Throwable e) {

		final var count = undelivered.incrementAndGet();
		final var reason = ExceptionUtils.getRootCauseMessage(e);
		final var now = System.nanoTime();
		final var last = lastWarnAt.get();
		final var isWarnTime = now - last >= WARN_INTERVAL_NANOS;

		if (isWarnTime && lastWarnAt.compareAndSet(last, now)) {

			undelivered.set(0);
			isWarned.set(true);

			Log.warnf("""
				%s MQTT messages were not delivered, the last one to %s - %s. Next failures are \
				logged at DEBUG for one minute.""", count, topic, reason);
		} else {
			Log.debugf("MQTT message to %s not delivered - %s", topic, reason);
		}

		return CompletableFuture.completedFuture(null);
	}

	private static boolean isOnlineMessage(final String payload) {
		return Strings.CI.equals(trim(payload), ONLINE);
	}
}
