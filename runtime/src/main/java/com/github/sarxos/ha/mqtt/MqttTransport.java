package com.github.sarxos.ha.mqtt;

import static com.github.sarxos.ha.mqtt.AvailabilityUpdater.isOnlineMessage;
import static com.github.sarxos.ha.runtime.DeviceRegistry.REGISTERED_PRIORITY;
import static com.github.sarxos.ha.utils.EntityUtils.isReducerEntity;
import static jakarta.enterprise.event.Reception.IF_EXISTS;
import static java.util.function.Predicate.not;
import static java.util.stream.Collectors.joining;
import static java.util.stream.Collectors.toSet;
import static org.apache.commons.lang3.StringUtils.EMPTY;
import static org.apache.commons.lang3.StringUtils.isBlank;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.apache.commons.lang3.Strings;
import org.eclipse.microprofile.reactive.messaging.Incoming;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.api.Tick;
import com.github.sarxos.ha.mqtt.OrphanDetector.DiscoveredEntity;
import com.github.sarxos.ha.runtime.CommandResult;
import com.github.sarxos.ha.runtime.DeviceDescriptor;
import com.github.sarxos.ha.runtime.DeviceReadyEvent;
import com.github.sarxos.ha.runtime.DeviceRegistry;
import com.github.sarxos.ha.runtime.EntityDescriptor;
import com.github.sarxos.ha.runtime.EntityState;
import com.github.sarxos.ha.runtime.ReducerStateCodec;
import com.github.sarxos.ha.runtime.RestoreEndedEvent;
import com.github.sarxos.ha.runtime.TickPriority;
import com.github.sarxos.ha.runtime.Values;
import com.github.sarxos.ha.utils.EntityUtils;

import io.quarkus.logging.Log;
import io.quarkus.runtime.StartupEvent;
import io.smallrye.common.annotation.Blocking;
import io.smallrye.reactive.messaging.mqtt.ReceivingMqttMessageMetadata;
import jakarta.annotation.Priority;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.ObservesAsync;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;


/**
 * Home Assistant over MQTT: discovery, retained states, availability (see
 * {@link AvailabilityUpdater}), commands, announcing again when Home Assistant comes online or the
 * connection to the broker comes back (see {@link StatusSubscriptionWatcher}), and restoring the
 * values of persistent entities (switches, numbers and states of reducers) retained by the broker
 * after a restart. The registry restores the values, see {@link DeviceRegistry#startRestore}.
 * Entities that are no longer in the code are removed from Home Assistant, see
 * {@link OrphanDetector}. Rejected commands are shown in Home Assistant, see
 * {@link RejectedCommands}. Messages go out through {@link MqttPublisher}.
 */
@Singleton
public class MqttTransport {

	/**
	 * Source of changes requested over MQTT.
	 */
	public static final String SOURCE = "mqtt";

	private static final String STATE_SUFFIX = "state";
	private static final String COMMAND_SUFFIX = "set";

	/**
	 * Field of a discovery config with the availability topic, which tells the owner. The configs of
	 * events have it, and the configs of entities from older versions.
	 */
	private static final String AVAILABILITY_TOPIC = "availability_topic";

	/**
	 * Path to the availability topic of the application in the config of an entity. It is the first
	 * one on the list, and tells the owner too.
	 */
	private static final String APPLICATION_AVAILABILITY = "/availability/0/topic";

	/**
	 * Path to the availability topic of the device in the config of an entity.
	 */
	private static final String DEVICE_AVAILABILITY = "/availability/1/topic";

	/**
	 * Field of a discovery config with the state topic.
	 */
	private static final String STATE_TOPIC = "state_topic";

	/**
	 * Retained discovery configs of the application, received at start, also before the startup
	 * event, to find the entities that are no longer in the code.
	 */
	private final OrphanDetector orphanDetector = new OrphanDetector();

	/**
	 * True when {@link #onStart} has started the restore and is about to announce the entities.
	 * <p>
	 * The connector subscribes to the Home Assistant status at about the same time as the
	 * application starts, so {@link #onStatusSubscribed} can be called before {@link #onStart}. It
	 * must not announce then. The restore has not started yet, so the persistent entities would
	 * publish their initial values over the values that the broker retains for them, and these values would
	 * be lost. While this flag is false, {@link #onStatusSubscribed} does nothing, and the entities
	 * are announced by {@link #onStart}.
	 */
	private volatile boolean isStarted;

	@Inject
	MqttPublisher publisher;

	@Inject
	AvailabilityUpdater availabilityUpdater;

	@Inject
	RejectedCommands rejectedCommands;

	@Inject
	DeviceRegistry registry;

	@Inject
	RetainedMessages retainedMessages;

	@Inject
	Topics topics;

	/**
	 * Settings of the transport - the restore window and the heartbeat.
	 */
	@Inject
	MqttConfig mqttConfig;

	/**
	 * Settings of the Home Assistant integration - whether orphans are removed.
	 */
	@Inject
	HomeAssistantConfig haConfig;

	@Inject
	ObjectMapper mapper;

	@Inject
	ReducerStateCodec reducerStates;

	/**
	 * Starts the restore of persistent entities and announces all entities, after the devices are
	 * validated. Persistent entities are switches, numbers and states of reducers that come back
	 * after a restart, see {@link EntityDescriptor#isPersistent()}. They are not published yet. They
	 * wait for their retained state from the broker until their device is ready, so a value set in
	 * Home Assistant before a restart is not overwritten with the initial value.
	 *
	 * @param event the startup event
	 */
	void onStart(@Observes @Priority(REGISTERED_PRIORITY + 100) final StartupEvent event) {

		final var entities = registry.entities();
		final var persistent = entities
			.stream()
			.filter(EntityUtils::isPersistentEntity)
			.toList();

		final var restoreWindow = mqttConfig.restoreWindow();

		// The restore waits for the values retained by the broker until the restore window is over.
		// The registry checks the end of the window only on a tick, so without ticks the restore
		// never ends.

		if (registry.isTicking()) {
			registry.startRestore(persistent, restoreWindow);

			// The broker may have sent the retained messages before the channels were connected,
			// and then they are lost. The channels are connected now, so ask for them again.
			//
			// This is a workaround for a bug in SmallRye Reactive Messaging, which is fixed, but not
			// released yet (5.0.0 still has the bug). When a new version with the fix is out, check
			// it, and simplify this code by removing the requestAgain() and its class.
			//
			// https://github.com/smallrye/smallrye-reactive-messaging/issues/3602

			retainedMessages.requestAgain();
		} else {
			Log.warn("""
				Ticks are disabled, so the restore window never ends. Values are not restored from \
				the broker, and entities that are no longer in the code are not removed from Home \
				Assistant. Set quarkus.iot-device.tick.enabled to true.""");
			registry.skipRestore();
			orphanDetector.cancel();
		}

		// The restore has started, so from now on the subscription to the Home Assistant status
		// can announce (when the connector subscribes to the status topic, onStatusSubscribed
		// publishes discovery, availability and states of all entities again). When the
		// connection to the broker is not there yet, the messages of the announce below are lost.
		// Then the subscription, which comes when the connection is there, announces again. The
		// flag is set before the announce below, and not after it. If it were set after, a
		// subscription that comes during the announce would do nothing.

		isStarted = true;

		announce();
	}

	/**
	 * Publishes discovery of the entities and of the rejected commands, availability and all
	 * states, except values still waiting for restore. The availability of the devices goes before
	 * that of the application, so a device that is not ready is never available for a moment.
	 */
	void announce() {

		final var entities = registry.entities();

		entities.forEach(this::publishDiscovery);
		rejectedCommands.announce();

		announceDevices();
		availabilityUpdater.announceOnline();

		entities
			.stream()
			.filter(not(registry::isHolding))
			.forEach(this::publishState);

		Log.infof("Announced %s entities to Home Assistant", entities.size());
	}

	/**
	 * Publishes the availability of all devices. A device can get ready on another thread at the
	 * same time. The check and the publication are one transaction, so an old answer never goes out
	 * after the message from {@link #onDeviceReady}.
	 */
	private void announceDevices() {
		registry
			.devices()
			.stream()
			.map(DeviceDescriptor::id)
			.forEach(id -> registry.transaction(() -> announceDevice(id)));
	}

	private void announceDevice(final String deviceId) {
		availabilityUpdater.announceDevice(deviceId, registry.isReady(deviceId));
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
	 * Announces all entities again when the application subscribed to the Home Assistant status,
	 * for example after a reconnection to the broker. The broker can have lost the retained
	 * discovery configs and states, and the messages published while the connection was down are
	 * not delivered.
	 * <p>
	 * When the subscription comes before {@link #onStart}, nothing is announced here. Then
	 * {@link #onStart} announces the entities, after it starts the restore, see {@link #isStarted}.
	 * <p>
	 * The subscription can come even before the messaging has created the channels, for example in a
	 * native image, which starts fast. This bean cannot be created then, because its publisher needs
	 * the outgoing channel. So the event does not create the bean, and only an existing one gets it.
	 *
	 * @param subscribed the event
	 * @see StatusSubscriptionWatcher
	 */
	void onStatusSubscribed(
		@ObservesAsync(notifyObserver = IF_EXISTS) final StatusSubscribedEvent subscribed) {

		if (isStarted) {
			Log.info("Subscribed to the Home Assistant status, announcing again");
			announce();
		}
	}

	/**
	 * Receives retained states from {@code <root>/+/+/state}. The broker delivers them right after
	 * subscription, which happens at start. Persistent entities take their value from here, so that
	 * thresholds and setting switches set in Home Assistant survive a restart of the application. The registry gives the
	 * value to the device, which restores it, see {@link DeviceRegistry#restoreValue}. A value that
	 * comes before the start, also before the devices exist, waits until the start. Later messages
	 * on these topics are the application's own publications, and the device ignores them.
	 * <p>
	 * Blocking, because the last value starts the device, which reads its sensors and checks its rules.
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
	void onTick(@Observes @Priority(TickPriority.TRANSPORTS) final Tick tick) {

		final var heartbeat = mqttConfig.heartbeat();

		// A tick.every(interval) counts how many ticks fit in the interval, and is true only on the
		// tick that ends a full interval. With a heartbeat of 60s and a tick of 1s, this is every
		// 60th tick.

		if (tick.every(heartbeat)) {

			// On every heartbeat, publish availability and every state again, so Home Assistant
			// recovers them even when the broker lost its retained messages or a publication was
			// dropped.

			announceDevices();
			availabilityUpdater.announceOnline();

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
	 * retains it for the next restart. The device becomes available after its states, so Home
	 * Assistant never shows the ones from before the restart.
	 *
	 * @param ready the event
	 */
	void onDeviceReady(@Observes final DeviceReadyEvent ready) {

		ready
			.entities()
			.forEach(this::publishState);

		announceDevice(ready.deviceId());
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
			.ifPresent(this::publishUnlessHeld);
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
	 * Not blocking, because the configs of all applications on the broker come here at start, and
	 * there can be thousands of them. A config that waits in the queue when the restore window ends
	 * is not checked, so all of them must be read before. That is why a config of another application
	 * is ignored at once, without a worker thread and without parsing. Only own configs are parsed,
	 * about one for each entity.
	 * <p>
	 * Public, because SmallRye Reactive Messaging calls it from a generated class. In dev mode that
	 * class has a different class loader, and it cannot call a package-private method.
	 *
	 * @param payload the discovery config, JSON
	 * @param metadata MQTT metadata with the discovery topic
	 */
	@Incoming("ha-discovery")
	public void onRetainedDiscovery(
		final String payload,
		final ReceivingMqttMessageMetadata metadata) {

		final var isRemoveOrphans = haConfig.removeOrphans();

		if (!isRemoveOrphans || !orphanDetector.isCollecting() || isBlank(payload)) {
			return;
		}

		// Most configs belong to other applications, so skip them before the parsing.

		if (!isForApplication(payload)) {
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

		final var ownTopic = json
			.path(AVAILABILITY_TOPIC)
			.stringValue(null);

		final var availability = json
			.at(APPLICATION_AVAILABILITY)
			.stringValue(ownTopic);

		final var device = json
			.at(DEVICE_AVAILABILITY)
			.stringValue(null);

		final var state = json
			.path(STATE_TOPIC)
			.stringValue(null);

		final var entity = new DiscoveredEntity(topic, availability, device, state);

		if (entity.isOwnedBy(topics.availability())) {
			orphanDetector.collect(entity);
		}
	}

	/**
	 * Checks whether a discovery config contains the availability topic of the application. A config
	 * without it cannot be an own one. A config with it can still belong to another application,
	 * for example when the topic is only a part of a longer one, so the owner is checked again after
	 * the parsing, see {@link DiscoveredEntity#isOwnedBy(String)}.
	 * <p>
	 * For example, this is a config of the application {@code barrel-guardian}. Its availability
	 * topic is {@code home/barrel-guardian/availability}.
	 *
	 * <pre>
	 * {
	 *   "name": "Pump",
	 *   "unique_id": "barrel_guardian_pump",
	 *   "default_entity_id": "switch.barrel_guardian_pump",
	 *   "device": {
	 *     "identifiers": ["barrel_guardian"],
	 *     "name": "Barrel Guardian",
	 *     "manufacturer": "DIY",
	 *     "model": "Barrel Guardian v1"
	 *   },
	 *   "availability": [
	 *     { "topic": "home/barrel-guardian/availability" },
	 *     { "topic": "home/barrel-guardian/barrel_guardian/availability" }
	 *   ],
	 *   "availability_mode": "all",
	 *   "state_topic": "home/barrel_guardian/pump/state",
	 *   "command_topic": "home/barrel_guardian/pump/set",
	 *   "payload_on": "ON",
	 *   "payload_off": "OFF",
	 *   "state_on": "ON",
	 *   "state_off": "OFF"
	 * }
	 * </pre>
	 *
	 * @param payload the discovery config, not parsed
	 * @return True when the config can be an own one
	 */
	private boolean isForApplication(final String payload) {
		return Strings.CS.contains(payload, topics.availability());
	}

	/**
	 * Removes entities (from Home Assistant) that are no longer in the code, when the restore
	 * window is over. Each orphan gets an empty retained config, so Home Assistant removes the
	 * entity, and an empty retained state, so the broker forgets its last value. The state is not
	 * cleared when an entity in the code uses the same state topic. This happens when an entity
	 * changed its type - the old config is under the old component, but the state topic is the
	 * same. The availability of a device that is no longer in the code is cleared too.
	 */
	private void removeOrphans() {

		final var entities = registry.entities();
		final var knownConfigTopics = knownConfigTopics(entities);
		final var knownStateTopics = entities
			.stream()
			.map(EntityState::address)
			.map(topics::state)
			.collect(toSet());
		final var knownDeviceTopics = registry
			.devices()
			.stream()
			.map(DeviceDescriptor::id)
			.map(topics::availability)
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
			Set quarkus.iot-device.home-assistant.remove-orphans to false to keep them.""", orphanTopics);

		for (final var orphan : orphans) {

			final var stateTopic = orphan.stateTopic();

			publisher.publish(orphan.configTopic(), EMPTY);

			if (stateTopic != null && !knownStateTopics.contains(stateTopic)) {
				publisher.publish(stateTopic, EMPTY);
			}
		}

		orphans
			.stream()
			.map(DiscoveredEntity::deviceTopic)
			.filter(Objects::nonNull)
			.filter(not(knownDeviceTopics::contains))
			.distinct()
			.forEach(topic -> publisher.publish(topic, EMPTY));
	}

	/**
	 * Returns the discovery topics of everything the application announces - the entities, and the
	 * event entities of the rejected commands.
	 */
	private Set<String> knownConfigTopics(final List<EntityState<?>> entities) {

		final var entityTopics = entities
			.stream()
			.map(EntityState::descriptor)
			.map(topics::discovery);
		final var rejectedCommandTopics = rejectedCommands
			.configTopics()
			.stream();

		return Stream
			.concat(entityTopics, rejectedCommandTopics)
			.collect(toSet());
	}

	private void execute(final EntityAddress address, final String payload) {

		final var result = registry.command(address, payload, SOURCE);

		// If command was rejected, tell Home Assistant the value did not change, so UI rewinds it
		// back to previous value. An entity that waits for its retained value is skipped, because
		// its initial value would overwrite the retained one on the broker.

		if (result instanceof CommandResult.Rejected) {
			registry
				.findEntity(address)
				.ifPresent(this::publishUnlessHeld);
		}
	}

	/**
	 * Publishes a state, except for an entity that waits for its retained value. Its state on the
	 * broker is the value to restore, and it must not be overwritten before the restore.
	 */
	private void publishUnlessHeld(final EntityState<?> state) {

		// Do not publish while the entity waits for its retained value from the broker.

		if (registry.isHolding(state)) {
			return;
		}

		publishState(state);
	}

	private void publishDiscovery(final EntityState<?> state) {

		final var descriptor = state.descriptor();
		final var payload = Discovery.payload(descriptor, topics);
		final var json = mapper.writeValueAsString(payload);

		publisher.publish(topics.discovery(descriptor), json);
	}

	private void publishState(final EntityState<?> state) {

		final var value = format(state);

		if (value != null) {
			publisher.publish(topics.state(state.address()), value);
		}
	}

	/**
	 * Formats the current value of an entity for its state topic. The state of a reducer goes out
	 * as JSON with its components, any other value as plain text.
	 *
	 * @param state the entity
	 * @return Text of the value, {@code null} when the entity has no value yet
	 */
	private String format(final EntityState<?> state) {

		final var value = state.get();

		if (isReducerEntity(state)) {
			return reducerStates.write(value);
		} else {
			return Values.format(value);
		}
	}
}
