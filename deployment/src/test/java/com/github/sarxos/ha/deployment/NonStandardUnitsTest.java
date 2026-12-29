package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.api.SensorDeviceClass.DISTANCE;
import static com.github.sarxos.ha.api.SensorDeviceClass.PRESSURE;
import static com.github.sarxos.ha.api.SensorDeviceClass.SOUND_PRESSURE;
import static com.github.sarxos.ha.api.SensorDeviceClass.VOLUME;
import static com.github.sarxos.ha.deployment.RetainedStates.publishedTo;
import static com.github.sarxos.ha.runtime.ModelConfig.NON_STANDARD_UNITS;
import static org.assertj.core.api.Assertions.assertThat;

import org.eclipse.microprofile.reactive.messaging.spi.Connector;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;

import io.quarkus.test.QuarkusExtensionTest;
import io.smallrye.reactive.messaging.memory.TestingConnector;
import jakarta.inject.Inject;
import tools.jackson.databind.ObjectMapper;


/**
 * Units from the configuration pass the check of the device class, and go to Home Assistant. The
 * configured list has white space around the units and an empty element, and both are ignored. The
 * prefix micro can be another character in the configuration than in the device, because both
 * characters look the same.
 */
class NonStandardUnitsTest {

	/**
	 * Microbars with the micro sign, as most keyboards type it.
	 */
	private static final String MICROBAR_WITH_MICRO_SIGN = "\u00B5bar";

	/**
	 * Microbars with the Greek letter mu, as Home Assistant has this prefix.
	 */
	private static final String MICROBAR_WITH_GREEK_MU = "\u03BCbar";

	/**
	 * Configured units, with white space and an empty element.
	 */
	private static final String UNITS = " furlong ,dBC,, fl. dr. ," + MICROBAR_WITH_MICRO_SIGN;

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Barrel.class, RetainedStates.class))
		.overrideConfigKey(NON_STANDARD_UNITS, UNITS);

	/**
	 * Device with a unit unknown to the extension in every sensor.
	 */
	@HaDevice(name = "Barrel")
	static class Barrel {

		/**
		 * Distance to the pump.
		 */
		@Sensor(
			name = "Distance",
			unit = "furlong",
			deviceClass = DISTANCE)
		State<Double> distance;

		/**
		 * Noise of the pump.
		 */
		@Sensor(
			name = "Noise",
			unit = "dBC",
			deviceClass = SOUND_PRESSURE)
		State<Double> noise;

		/**
		 * Volume of water, in a unit with a space inside.
		 */
		@Sensor(
			name = "Volume",
			unit = "fl. dr.",
			deviceClass = VOLUME)
		State<Double> volume;

		/**
		 * Pressure of the water, with the other micro character than in the configuration.
		 */
		@Sensor(
			name = "Pressure",
			unit = MICROBAR_WITH_GREEK_MU,
			deviceClass = PRESSURE)
		State<Double> pressure;
	}

	@Inject
	@Connector(TestingConnector.CONNECTOR)
	TestingConnector mqtt;

	@Inject
	ObjectMapper mapper;

	@ParameterizedTest
	@CsvSource({
		"distance, furlong",
		"noise,    dBC",
		"volume,   fl. dr.",
		"pressure, " + MICROBAR_WITH_GREEK_MU
	})
	void test_announcesConfiguredUnit(final String entityId, final String expected) {

		final var topic = String.join("/", "homeassistant", "sensor", "barrel", entityId, "config");
		final var payloads = publishedTo(mqtt, topic);

		assertThat(payloads).isNotEmpty();

		final var config = mapper.readTree(payloads.getFirst());

		assertThat(config.path("unit_of_measurement").stringValue()).isEqualTo(expected);
	}
}
