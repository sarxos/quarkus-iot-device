package com.github.sarxos.ha.examples.greenhouse;

import static com.github.sarxos.ha.examples.greenhouse.AirThermometerSim.AMPLITUDE;
import static com.github.sarxos.ha.examples.greenhouse.AirThermometerSim.AVERAGE;
import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;


/**
 * The air temperature is a sensor method. The framework reads it every 30 seconds, and the fan
 * follows its changes like for any other entity. A held value overrides the readings, so the fan
 * logic is tested with exact temperatures.
 */
@QuarkusTest
class GreenhouseTest {

	@Inject
	DeviceProbe<Greenhouse> probe;

	@BeforeEach
	void reset() {
		probe
			.accept("max_temperature", "28")
			.hold("air_temperature", 20.0)
			.expect("fan", false);
	}

	@AfterEach
	void releaseSensor() {
		probe.release("air_temperature");
	}

	@Test
	void test_readsThermometerEvery30Seconds() {

		probe
			.release("air_temperature")
			.advance(ofSeconds(30));

		final Double temperature = probe.get("air_temperature");

		assertThat(temperature).isBetween(AVERAGE - AMPLITUDE, AVERAGE + AMPLITUDE);
	}

	@Test
	void test_runsFanAboveMaxTemperature() {
		probe
			.hold("air_temperature", 28.5)
			.expect("fan", true)
			.hold("air_temperature", 28.0)
			.expect("fan", false);
	}

	@Test
	void test_newMaxTemperatureTakesEffectWithNextReading() {
		probe
			.accept("max_temperature", "25")
			.expect("fan", false)
			.hold("air_temperature", 26.0)
			.expect("fan", true);
	}
}
