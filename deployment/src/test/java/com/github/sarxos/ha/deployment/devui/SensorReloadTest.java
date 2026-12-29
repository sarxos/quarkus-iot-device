package com.github.sarxos.ha.deployment.devui;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;

import org.jboss.shrinkwrap.api.asset.StringAsset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.devui.tests.DevUIJsonRPCTest;
import io.quarkus.test.QuarkusDevModeTest;


/**
 * In dev mode, changed sensors of a device work after the reload. A changed body of a sampling sensor
 * method gives the new value, and the computed sensor that calls the method follows it. A new field
 * with a source is sampled like the fields that were there before.
 */
class SensorReloadTest extends DevUIJsonRPCTest {

	private static final Duration TIMEOUT = Duration.ofSeconds(20);

	// The test kit turns the ticks off with ordinal 275, above application.properties. The test
	// needs real ticks, so its config source has a higher ordinal.

	private static final String CONFIG = """
		config_ordinal = 300
		quarkus.iot-device.tick.enabled = true
		""";

	/**
	 * Comment in the source of the device, after which the test adds a field.
	 */
	private static final String FIELDS = "// Fields with a source.\n";

	@RegisterExtension
	static final QuarkusDevModeTest TEST = new QuarkusDevModeTest()
		.withApplicationRoot(root -> root
			.addClasses(ReloadedMeter.class)
			.addAsResource(new StringAsset(CONFIG), "META-INF/microprofile-config.properties"));

	SensorReloadTest() {
		super("quarkus-home-assistant");
	}

	@Test
	void test_reloadedBodyGivesNewValue() throws Exception {

		awaitValue("doubled", 6.0);

		TEST.modifySourceFile(ReloadedMeter.class, SensorReloadTest::returnFour);

		awaitValue("flow", 4.0);
		awaitValue("doubled", 8.0);
	}

	@Test
	void test_fieldAddedInReloadIsSampled() throws Exception {

		awaitValue("pressure", 2.0);

		TEST.modifySourceFile(ReloadedMeter.class, SensorReloadTest::addTemperature);

		awaitValue("temperature", 20.0);
		awaitValue("pressure", 2.0);
	}

	/**
	 * Changes the value returned by the sampling method.
	 *
	 * @param source the source of the device class
	 * @return Source with the new value
	 */
	private static String returnFour(final String source) {
		return source.replace("return 3.0;", "return 4.0;");
	}

	/**
	 * Adds a sampled field above the field with the pressure.
	 *
	 * @param source the source of the device class
	 * @return Source with the new field
	 */
	private static String addTemperature(final String source) {

		final var temperature = """
			@Sampling(every = "1s")
			@Sensor(name = "Temperature")
			State<Double> temperature = Source.of(Pipe::temperature);

			""";

		return source.replace(FIELDS, FIELDS + temperature);
	}

	/**
	 * Waits until the entity has the expected value.
	 *
	 * @param id the entity id
	 * @param expected the expected value
	 * @throws Exception when the call of the Dev UI fails
	 */
	private void awaitValue(final String id, final double expected) throws Exception {

		final var deadline = Instant
			.now()
			.plus(TIMEOUT);

		Double last = null;

		while (Instant.now().isBefore(deadline)) {

			last = value(id);

			if (last != null && last == expected) {
				return;
			}

			Thread.sleep(200);
		}

		assertThat(last).isEqualTo(expected);
	}

	/**
	 * Reads the value of the entity from the Dev UI.
	 *
	 * @param id the entity id
	 * @return Value, or null when the entity has none yet
	 * @throws Exception when the call of the Dev UI fails
	 */
	private Double value(final String id) throws Exception {

		final var entities = executeJsonRPCMethod("getDevices")
			.get(0)
			.get("entities");

		for (final var entity : entities) {

			final var matching = entity
				.get("id")
				.asString()
				.equals(id);

			if (matching && entity.has("value")) {
				return entity
					.get("value")
					.asDouble();
			}
		}

		return null;
	}
}
