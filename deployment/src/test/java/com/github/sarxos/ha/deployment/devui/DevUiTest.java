package com.github.sarxos.ha.deployment.devui;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.jboss.shrinkwrap.api.asset.StringAsset;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;

import io.quarkus.devui.tests.DevUIJsonRPCTest;
import io.quarkus.test.QuarkusDevModeTest;
import tools.jackson.databind.JsonNode;


/**
 * The JSON-RPC methods of dev mode give devices and entities with their current values, change
 * values with commands validated like commands from Home Assistant, and give a Home Assistant
 * dashboard card for each device.
 */
class DevUiTest extends DevUIJsonRPCTest {

	private static final String CONFIG = """
		quarkus.iot-device.tick.enabled = false
		""";

	@RegisterExtension
	static final QuarkusDevModeTest TEST = new QuarkusDevModeTest()
		.withApplicationRoot(root -> root
			.addClasses(Heater.class)
			.addAsResource(new StringAsset(CONFIG), "application.properties"));

	DevUiTest() {
		super("quarkus-home-assistant");
	}

	/**
	 * All tests share one application. Puts the target back, so the order of tests does not
	 * matter.
	 */
	@AfterEach
	void resetTarget() throws Exception {
		command("heater", "target", "21");
	}

	@Test
	void test_listsDevicesWithEntities() throws Exception {

		final var devices = executeJsonRPCMethod("getDevices");
		final var heater = devices.get(0);
		final var entities = heater.get("entities");

		assertThat(devices.size()).isEqualTo(1);
		assertThat(heater.get("id").asString()).isEqualTo("heater");
		assertThat(heater.get("beanClass").asString()).isEqualTo(Heater.class.getName());
		assertThat(entities.size()).isEqualTo(3);
	}

	@Test
	void test_givesCurrentValues() throws Exception {

		final var entities = executeJsonRPCMethod("getDevices")
			.get(0)
			.get("entities");

		final var enabled = entities.get(0);
		final var target = entities.get(1);
		final var power = entities.get(2);

		assertThat(enabled.get("id").asString()).isEqualTo("enabled");
		assertThat(enabled.get("kind").asString()).isEqualTo("switch");
		assertThat(enabled.get("writable").asBoolean()).isTrue();
		assertThat(enabled.get("value").asBoolean()).isFalse();

		assertThat(target.get("value").asDouble()).isEqualTo(21.0);
		assertThat(target.get("min").asDouble()).isEqualTo(5.0);
		assertThat(target.get("max").asDouble()).isEqualTo(30.0);

		// The ticks are disabled, but the device reads its sensors at the start.

		assertThat(power.get("every").asString()).isEqualTo("1m");
		assertThat(power.has("value")).isTrue();
	}

	@Test
	void test_appliesAcceptedCommand() throws Exception {

		final var result = command("heater", "target", "25");
		final var target = entity("target");

		assertThat(result.get("accepted").asBoolean()).isTrue();
		assertThat(target.get("value").asDouble()).isEqualTo(25.0);
	}

	@Test
	void test_rejectsCommandOutsideRange() throws Exception {

		final var result = command("heater", "target", "99");
		final var target = entity("target");

		assertThat(result.get("accepted").asBoolean()).isFalse();
		assertThat(result.get("reason").asString()).contains("outside range");
		assertThat(target.get("value").asDouble()).isNotEqualTo(99.0);
	}

	@Test
	void test_returnsLovelaceCardOfDevice() throws Exception {

		final var params = Map.<String, Object> of("device", "heater");
		final var card = executeJsonRPCMethod("getLovelaceCard", params)
			.asString();

		assertThat(card)
			.startsWith("type: vertical-stack")
			.contains("title: \"Heater\"")
			.contains("- entity: switch.heater_enabled")
			.contains("- entity: number.heater_target")
			.contains("- entity: sensor.heater_power");
	}

	private JsonNode command(final String device, final String entity, final String value) throws Exception {

		final var params = Map.<String, Object> of(
			"device", device,
			"entity", entity,
			"value", value);

		return executeJsonRPCMethod("command", params);
	}

	private JsonNode entity(final String id) throws Exception {

		final var entities = executeJsonRPCMethod("getDevices")
			.get(0)
			.get("entities");

		for (final var entity : entities) {

			final var matching = entity
				.get("id")
				.asString()
				.equals(id);

			if (matching) {
				return entity;
			}
		}

		throw new AssertionError("No entity " + id);
	}

	@HaDevice(
		id = "heater",
		name = "Heater")
	static class Heater {

		@Switch(name = "Enabled")
		State<Boolean> enabled;

		@Numeric(
			name = "Target",
			unit = "°C",
			min = 5,
			max = 30,
			initial = 21)
		State<Double> target;

		@Sampling(every = "60s")
		@Sensor(
			name = "Power",
			unit = "W")
		double power() {
			return 15.0;
		}
	}
}
