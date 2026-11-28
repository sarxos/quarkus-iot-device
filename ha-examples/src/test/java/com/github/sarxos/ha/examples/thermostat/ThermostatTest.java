package com.github.sarxos.ha.examples.thermostat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;


/**
 * The whole thermostat. The temperature sensor is held at chosen values, so the simulated room
 * does not interfere.
 */
@QuarkusTest
class ThermostatTest {

	@Inject
	DeviceProbe<Thermostat> probe;

	@BeforeEach
	void reset() {
		probe
			.accept("comfort_temperature", "21")
			.accept("eco_temperature", "17")
			.accept("hysteresis", "0.5")
			.accept("eco_mode", "OFF")
			.hold("temperature", 25.0)
			.expect("heating", false);
	}

	@AfterEach
	void releaseSensor() {
		probe.release("temperature");
	}

	@Test
	void test_heatsBelowDeadBandAndStopsAboveIt() {
		probe
			.hold("temperature", 20.0)
			.expect("heating", true)
			.hold("temperature", 21.0)
			.expect("heating", true)
			.hold("temperature", 21.5)
			.expect("heating", false)
			.hold("temperature", 21.0)
			.expect("heating", false);
	}

	@Test
	void test_ecoModeSwitchesToEcoSetpoint() {
		probe
			.hold("temperature", 20.0)
			.expect("heating", true)
			.accept("eco_mode", "ON")
			.expect("heating", false)
			.hold("temperature", 16.5)
			.expect("heating", true);
	}

	@Test
	void test_newSetpointTakesEffectImmediately() {
		probe
			.hold("temperature", 21.0)
			.expect("heating", false)
			.accept("comfort_temperature", "23")
			.expect("heating", true);
	}

	@Test
	void test_rejectsEcoNotBelowComfort() {
		probe
			.reject("eco_temperature", "22")
			.expect("eco_temperature", 17.0)
			.reject("comfort_temperature", "17")
			.expect("comfort_temperature", 21.0);
	}

	@Test
	void test_rejectsCommandsToHeatingIndicator() {
		probe
			.reject("heating", "ON")
			.expect("heating", false);
	}
}
