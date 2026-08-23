package com.github.sarxos.ha.mqtt;

import static org.apache.commons.lang3.StringUtils.isBlank;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.github.sarxos.ha.runtime.DeviceDescriptor;
import com.github.sarxos.ha.runtime.EntityDescriptor;


/**
 * Builds Home Assistant MQTT discovery payloads from entity descriptors.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class Discovery {

	private static final String ON = "ON";
	private static final String OFF = "OFF";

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

		payload.put("name", entity.name());
		payload.put("unique_id", device.id() + "_" + entity.id());
		payload.put("device", device(device));
		payload.put("availability_topic", topics.availability());
		payload.put("state_topic", topics.state(address));

		switch (entity.kind()) {
			case SENSOR -> sensor(payload, entity);
			case BINARY_SENSOR -> binarySensor(payload, entity);
			case SWITCH -> switchEntity(payload, topics.command(address));
			case NUMERIC -> numeric(payload, entity, topics.command(address));
		}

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

	private static void switchEntity(final Map<String, Object> payload, final String commandTopic) {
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
