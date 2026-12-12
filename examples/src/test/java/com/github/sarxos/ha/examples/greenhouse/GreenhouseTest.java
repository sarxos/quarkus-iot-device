package com.github.sarxos.ha.examples.greenhouse;

import static com.github.sarxos.ha.examples.greenhouse.AirThermometerSim.AMPLITUDE;
import static com.github.sarxos.ha.examples.greenhouse.AirThermometerSim.AVERAGE;
import static com.github.sarxos.ha.examples.greenhouse.GreenhouseMeta.Entities.AIR_TEMPERATURE;
import static com.github.sarxos.ha.examples.greenhouse.GreenhouseMeta.Entities.FAN;
import static com.github.sarxos.ha.examples.greenhouse.GreenhouseMeta.Entities.MAX_TEMPERATURE;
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
			.accept(MAX_TEMPERATURE, "28")
			.hold(AIR_TEMPERATURE, 20.0)
			.expect(FAN, false);
	}

	@AfterEach
	void releaseSensor() {
		probe.release(AIR_TEMPERATURE);
	}

	@Test
	void test_readsThermometerEvery30Seconds() {

		probe
			.release(AIR_TEMPERATURE)
			.advance(ofSeconds(30));

		final Double temperature = probe.get(AIR_TEMPERATURE);

		assertThat(temperature).isBetween(AVERAGE - AMPLITUDE, AVERAGE + AMPLITUDE);
	}

	@Test
	void test_runsFanAboveMaxTemperature() {
		probe
			.hold(AIR_TEMPERATURE, 28.5)
			.expect(FAN, true)
			.hold(AIR_TEMPERATURE, 28.0)
			.expect(FAN, false);
	}

	@Test
	void test_newMaxTemperatureTakesEffectWithNextReading() {
		probe
			.accept(MAX_TEMPERATURE, "25")
			.expect(FAN, false)
			.hold(AIR_TEMPERATURE, 26.0)
			.expect(FAN, true);
	}
}
