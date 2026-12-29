package com.github.sarxos.ha.mqtt;

import static com.github.sarxos.ha.runtime.Names.objectId;
import static org.apache.commons.lang3.StringUtils.isBlank;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.github.sarxos.ha.runtime.DeviceDescriptor;
import com.github.sarxos.ha.runtime.EntityDescriptor;
import com.github.sarxos.ha.runtime.ReducerStateCodec;


/**
 * Builds Home Assistant MQTT discovery payloads from entity descriptors.
 */
final class Discovery {

	private static final String ON = "ON";
	private static final String OFF = "OFF";

	/**
	 * Home Assistant component of event entities.
	 */
	private static final String EVENT = "event";

	/**
	 * Device class of a sensor with a fixed list of values.
	 */
	private static final String ENUM = "enum";

	/**
	 * Category of the entities that show how the device works. Home Assistant lists them apart from
	 * the main ones.
	 */
	private static final String DIAGNOSTIC = "diagnostic";

	/**
	 * Takes the name of the state from the JSON of a reducer state, see {@link ReducerStateCodec}.
	 */
	private static final String STATE_TEMPLATE = "{{ value_json.%s }}"
		.formatted(ReducerStateCodec.STATE);

	/**
	 * Takes the attributes from the same JSON. Home Assistant expects a JSON object as the result.
	 */
	private static final String ATTRIBUTES_TEMPLATE = "{{ value_json.%s | tojson }}"
		.formatted(ReducerStateCodec.ATTRIBUTES);

	private Discovery() {
		// I am utility dude.
	}

	/**
	 * Builds the discovery payload of an entity.
	 *
	 * @param entity the entity descriptor
	 * @param topics the topic layout
	 * @return Payload to be serialised as JSON, in a stable key order
	 */
	static Map<String, Object> payload(final EntityDescriptor entity, final Topics topics) {

		final var device = entity.device();
		final var address = entity.address();
		final var payload = new LinkedHashMap<String, Object>();
		final var uniqueId = objectId(device.id(), entity.id());

		payload.put("name", entity.name());
		payload.put("unique_id", uniqueId);
		payload.put("default_entity_id", entity.homeAssistantId());
		payload.put("device", device(device));
		payload.put("availability_topic", topics.availability());
		payload.put("state_topic", topics.state(address));
		putIfPresent(payload, "icon", entity.icon());

		switch (entity.kind()) {
			case SENSOR -> sensor(payload, entity);
			case BINARY_SENSOR -> binarySensor(payload, entity);
			case SWITCH -> switchEntity(payload, entity, topics.command(address));
			case NUMERIC -> numeric(payload, entity, topics.command(address));
			case REDUCER -> reducer(payload, entity, topics.state(address));
		}

		return payload;
	}

	/**
	 * Returns the discovery config of an event entity of a device. The entity is not in the device
	 * model - the transport adds it. Its unique identifier has a colon, which an entity identifier
	 * from the model never has, so it never clashes with an entity of the device.
	 *
	 * @param device the device
	 * @param eventId event identifier, unique in the device
	 * @param name name shown in Home Assistant
	 * @param eventTypes types of the events
	 * @param topics topic layout
	 * @return Discovery config
	 */
	static Map<String, Object> event(
		final DeviceDescriptor device,
		final String eventId,
		final String name,
		final List<String> eventTypes,
		final Topics topics) {

		final var payload = new LinkedHashMap<String, Object>();

		payload.put("name", name);
		payload.put("unique_id", device.id() + ":" + eventId);
		payload.put("default_entity_id", device.homeAssistantId(EVENT, eventId));
		payload.put("device", device(device));
		payload.put("availability_topic", topics.availability());
		payload.put("state_topic", topics.event(device.id(), eventId));
		payload.put("event_types", eventTypes);
		payload.put("entity_category", DIAGNOSTIC);

		return payload;
	}

	private static void sensor(final Map<String, Object> payload, final EntityDescriptor entity) {
		putIfPresent(payload, "unit_of_measurement", entity.unit());
		putIfPresent(payload, "device_class", entity.deviceClass());
		putIfPresent(payload, "state_class", entity.stateClass());
	}

	private static void binarySensor(final Map<String, Object> payload, final EntityDescriptor entity) {
		putIfPresent(payload, "device_class", entity.deviceClass());
		payload.put("payload_on", ON);
		payload.put("payload_off", OFF);
	}

	private static void switchEntity(
		final Map<String, Object> payload,
		final EntityDescriptor entity,
		final String commandTopic) {

		putIfPresent(payload, "device_class", entity.deviceClass());
		payload.put("command_topic", commandTopic);
		payload.put("payload_on", ON);
		payload.put("payload_off", OFF);
		payload.put("state_on", ON);
		payload.put("state_off", OFF);
	}

	private static void numeric(
		final Map<String, Object> payload,
		final EntityDescriptor entity,
		final String commandTopic) {

		payload.put("command_topic", commandTopic);
		payload.put("min", entity.min());
		payload.put("max", entity.max());
		payload.put("step", entity.step());
		payload.put("mode", entity.mode());
		putIfPresent(payload, "unit_of_measurement", entity.unit());
		putIfPresent(payload, "device_class", entity.deviceClass());
	}

	/**
	 * Describes the state of a reducer - a diagnostic sensor with a fixed list of values. The state
	 * and its attributes come from one topic, so Home Assistant never shows the attributes of
	 * another state.
	 *
	 * @param payload the discovery payload to fill
	 * @param entity the descriptor of the state
	 * @param stateTopic the state topic
	 */
	private static void reducer(
		final Map<String, Object> payload,
		final EntityDescriptor entity,
		final String stateTopic) {

		final var stateNames = entity
			.reduction()
			.stateNames();

		payload.put("value_template", STATE_TEMPLATE);
		payload.put("json_attributes_topic", stateTopic);
		payload.put("json_attributes_template", ATTRIBUTES_TEMPLATE);
		payload.put("device_class", ENUM);
		payload.put("options", stateNames);
		payload.put("entity_category", DIAGNOSTIC);
	}

	private static Map<String, Object> device(final DeviceDescriptor device) {

		final var payload = new LinkedHashMap<String, Object>();

		payload.put("identifiers", List.of(device.id()));
		payload.put("name", device.name());
		putIfPresent(payload, "manufacturer", device.manufacturer());
		putIfPresent(payload, "model", device.model());

		return payload;
	}

	private static void putIfPresent(final Map<String, Object> map, final String key, final String value) {
		if (!isBlank(value)) {
			map.put(key, value);
		}
	}
}
