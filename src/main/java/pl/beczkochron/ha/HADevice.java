package pl.beczkochron.ha;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;

import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.quarkus.logging.Log;


/**
 * Home Assistant device over MQTT. Registers entities with MQTT discovery, so HA creates the
 * device without any YAML. Port of ha_device.py.
 *
 * Discovery topic is homeassistant/&lt;component&gt;/&lt;device_id&gt;/&lt;entity_id&gt;/config.
 *
 * @author Bartosz Firyn (sarxos)
 */
public abstract class HADevice {

	private static final String DISCOVERY_PREFIX = "homeassistant";

	private final ObjectMapper mapper = new ObjectMapper();
	private final Map<String, Entity> entities = new LinkedHashMap<>();
	private final Map<String, Object> device = new LinkedHashMap<>();
	private final List<BiConsumer<Entity, String>> stateListeners = new ArrayList<>();
	private final String deviceId;

	private MqttClient client;

	protected HADevice(final String deviceId, final String name, final String manufacturer, final String model) {
		this.deviceId = deviceId;
		this.device.put("identifiers", List.of(deviceId));
		this.device.put("name", name);
		this.device.put("manufacturer", manufacturer);
		this.device.put("model", model);
	}

	protected void register(final Entity entity) {
		entities.put(entity.id(), entity);
	}

	public String deviceId() {
		return deviceId;
	}

	public Map<String, Entity> entities() {
		return entities;
	}

	/**
	 * @param listener called with each published state, for example to update web UI
	 */
	public void onState(final BiConsumer<Entity, String> listener) {
		stateListeners.add(listener);
	}

	public void connect(final String host, final int port, final Optional<String> username, final Optional<String> password) throws MqttException {

		final var uri = "tcp://" + host + ":" + port;
		final var options = new MqttConnectOptions();

		options.setAutomaticReconnect(true);
		options.setCleanSession(true);

		username.ifPresent(options::setUserName);
		password.ifPresent(p -> options.setPassword(p.toCharArray()));

		client = new MqttClient(uri, deviceId, new MemoryPersistence());
		client.connect(options);

		for (final var entity : entities.values()) {
			if (entity.isWritable()) {
				client.subscribe(entity.commandTopic(deviceId), (topic, message) -> onMessage(entity, message));
			}
		}

		Log.infof("Connected to MQTT %s", uri);
	}

	public void publishDiscovery() {
		for (final var entity : entities.values()) {
			final var topic = DISCOVERY_PREFIX + "/" + entity.component() + "/" + deviceId + "/" + entity.id() + "/config";
			final var payload = entity.discovery(deviceId, device, deviceId);
			publish(topic, json(payload), true);
		}
	}

	public void publishStates() {
		for (final var entity : entities.values()) {
			publish(entity.stateTopic(deviceId), entity.state(), false);
			stateListeners.forEach(l -> l.accept(entity, entity.state()));
		}
	}

	/**
	 * Device logic, called periodically.
	 */
	public abstract void loop();

	/**
	 * Called after HA changed the entity.
	 *
	 * @param entity the entity HA changed
	 * @param value the raw value
	 */
	protected void onCommand(final Entity entity, final String value) {
		// nothing by default
	}

	/**
	 * Applies a command from any source, MQTT or web UI.
	 *
	 * @param entityId the entity id
	 * @param value the raw value
	 */
	public void command(final String entityId, final String value) {

		final var entity = entities.get(entityId);

		if (entity == null || !entity.isWritable()) {
			Log.warnf("Ignored command for %s", entityId);
			return;
		}

		apply(entity, value);
	}

	private void onMessage(final Entity entity, final MqttMessage message) {
		apply(entity, new String(message.getPayload(), StandardCharsets.UTF_8));
	}

	private void apply(final Entity entity, final String value) {

		Log.infof("Command %s = %s", entity.id(), value);

		entity.command(value);
		onCommand(entity, value);
		publish(entity.stateTopic(deviceId), entity.state(), false);
		stateListeners.forEach(l -> l.accept(entity, entity.state()));
	}

	/**
	 * Discovery must be retained, otherwise HA forgets the device after its restart.
	 */
	private void publish(final String topic, final String payload, final boolean retained) {

		if (client == null || !client.isConnected()) {
			return;
		}

		try {
			client.publish(topic, payload.getBytes(StandardCharsets.UTF_8), 1, retained);
		} catch (final MqttException e) {
			Log.warnf(e, "Cannot publish to %s", topic);
		}
	}

	private String json(final Object value) {
		try {
			return mapper.writeValueAsString(value);
		} catch (final JsonProcessingException e) {
			throw new IllegalStateException(e);
		}
	}
}
