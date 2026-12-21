package com.github.sarxos.ha.projection;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;


/**
 * The card lists every entity of the device and draws the history of its measurement sensors.
 */
class LovelaceCardTest {

	private static final String TANK = "Rain \"tank\"";

	@Test
	void test_listsEntitiesAndDrawsHistoryOfMeasurements() {

		final var level = sensor("sensor.tank_01_level", "measurement");
		final var pump = entity("switch.tank_01_pump");
		final var upper = entity("number.tank_01_upper_level");
		final var leak = entity("binary_sensor.tank_01_leak");
		final var device = device(TANK, level, pump, upper, leak);

		final var yaml = LovelaceCard.yaml(device);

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

		final var uptime = sensor("sensor.tank_01_uptime", "total_increasing");
		final var device = device(TANK, uptime);

		final var yaml = LovelaceCard.yaml(device);

		assertThat(yaml)
			.contains("- entity: sensor.tank_01_uptime")
			.doesNotContain("history-graph");
	}

	@Test
	void test_writesEmptyListForDeviceWithoutEntities() {

		final var device = device(TANK);
		final var yaml = LovelaceCard.yaml(device);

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

		final var device = device("Tank\r\n\u0007");
		final var yaml = LovelaceCard.yaml(device);

		assertThat(yaml).contains("title: \"Tank\\u000d\\n\\u0007\"\n");
	}

	/**
	 * Makes the view of a device with the given entities.
	 *
	 * @param name the device name, the title of the card
	 * @param entities the views of the entities
	 * @return View of the device
	 */
	private static DeviceView device(final String name, final EntityView... entities) {
		return new DeviceView("tank_01", name, "", "", "Tank", List.of(entities));
	}

	/**
	 * Makes the view of an entity that is not a sensor.
	 *
	 * @param homeAssistantId the identifier in Home Assistant
	 * @return View of the entity
	 */
	private static EntityView entity(final String homeAssistantId) {
		return sensor(homeAssistantId, null);
	}

	/**
	 * Makes the view of a sensor.
	 *
	 * @param homeAssistantId the identifier in Home Assistant
	 * @param stateClass the state class, may be {@code null}
	 * @return View of the sensor
	 */
	private static EntityView sensor(final String homeAssistantId, final String stateClass) {
		return EntityView
			.builder()
			.homeAssistantId(homeAssistantId)
			.stateClass(stateClass)
			.build();
	}
}
