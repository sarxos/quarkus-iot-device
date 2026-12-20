package com.github.sarxos.ha.projection;

import static com.github.sarxos.ha.api.BinarySensorDeviceClass.MOISTURE;
import static com.github.sarxos.ha.api.StateClass.MEASUREMENT;
import static com.github.sarxos.ha.api.StateClass.TOTAL_INCREASING;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.runtime.DeviceDescriptor;
import com.github.sarxos.ha.runtime.EntityDescriptor;
import com.github.sarxos.ha.runtime.EntityKind;


/**
 * The card lists every entity of the device and draws the history of its measurement sensors.
 */
class LovelaceCardTest {

	private static final DeviceDescriptor TANK = new DeviceDescriptor("tank_01", "Rain \"tank\"", "", "", Object.class);

	@Test
	void test_listsEntitiesAndDrawsHistoryOfMeasurements() {

		final var level = entity("level", EntityKind.SENSOR)
			.stateClass(MEASUREMENT)
			.build();
		final var pump = entity("pump", EntityKind.SWITCH)
			.build();
		final var upper = entity("upper_level", EntityKind.NUMERIC).build();
		final var leak = entity("leak", EntityKind.BINARY_SENSOR)
			.deviceClass(MOISTURE)
			.build();

		final var yaml = LovelaceCard.yaml(TANK, List.of(level, pump, upper, leak));

		assertThat(yaml).isEqualTo("""
			type: vertical-stack
			cards:
			  - type: entities
			    title: "Rain \\"tank\\""
			    entities:
			      - entity: sensor.tank_01_level
			      - entity: switch.tank_01_pump
			      - entity: number.tank_01_upper_level
			      - entity: binary_sensor.tank_01_leak
			  - type: history-graph
			    hours_to_show: 24
			    entities:
			      - entity: sensor.tank_01_level
			""");
	}

	@Test
	void test_leavesOutHistoryWithoutMeasurements() {

		final var uptime = entity("uptime", EntityKind.SENSOR)
			.stateClass(TOTAL_INCREASING)
			.build();

		final var yaml = LovelaceCard.yaml(TANK, List.of(uptime));

		assertThat(yaml)
			.contains("- entity: sensor.tank_01_uptime")
			.doesNotContain("history-graph");
	}

	/**
	 * Starts an entity of the test device.
	 *
	 * @param id the entity identifier, also used as its name
	 * @param kind the entity kind
	 * @return Builder with device, identifier, name, kind and value type set
	 */
	@Test
	void test_writesEmptyListForDeviceWithoutEntities() {

		final var yaml = LovelaceCard.yaml(TANK, List.of());

		assertThat(yaml).isEqualTo("""
			type: vertical-stack
			cards:
			  - type: entities
			    title: "Rain \\"tank\\""
			    entities: []
			""");
	}

	@Test
	void test_escapesControlCharactersInTitle() {

		final var device = new DeviceDescriptor("tank_02", "Tank\r\n\u0007", "", "", Object.class);
		final var yaml = LovelaceCard.yaml(device, List.of());

		assertThat(yaml).contains("title: \"Tank\\u000d\\n\\u0007\"\n");
	}

	private static EntityDescriptor.Builder entity(final String id, final EntityKind kind) {

		final var valueType = valueType(kind);

		return EntityDescriptor
			.builder()
			.device(TANK)
			.id(id)
			.name(id)
			.kind(kind)
			.valueType(valueType);
	}

	/**
	 * Returns the value type of an entity kind - a boolean for switches and binary sensors, a
	 * number for the others.
	 *
	 * @param kind the entity kind
	 * @return Value type
	 */
	private static Class<?> valueType(final EntityKind kind) {
		return switch (kind) {
			case SWITCH, BINARY_SENSOR -> Boolean.class;
			case SENSOR, NUMERIC -> Double.class;
		};
	}
}
