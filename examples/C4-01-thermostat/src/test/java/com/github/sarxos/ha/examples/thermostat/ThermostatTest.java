package com.github.sarxos.ha.examples.thermostat;

import static com.github.sarxos.ha.examples.thermostat.ThermostatMeta.Entities.COMFORT_TEMPERATURE;
import static com.github.sarxos.ha.examples.thermostat.ThermostatMeta.Entities.ECO_MODE;
import static com.github.sarxos.ha.examples.thermostat.ThermostatMeta.Entities.ECO_TEMPERATURE;
import static com.github.sarxos.ha.examples.thermostat.ThermostatMeta.Entities.HEATING;
import static com.github.sarxos.ha.examples.thermostat.ThermostatMeta.Entities.HYSTERESIS;
import static com.github.sarxos.ha.examples.thermostat.ThermostatMeta.Entities.TEMPERATURE;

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
			.accept(COMFORT_TEMPERATURE, "21")
			.accept(ECO_TEMPERATURE, "17")
			.accept(HYSTERESIS, "0.5")
			.accept(ECO_MODE, "OFF")
			.hold(TEMPERATURE, 25.0)
			.expect(HEATING, false);
	}

	@AfterEach
	void releaseSensor() {
		probe.release(TEMPERATURE);
	}

	@Test
	void test_heatsBelowDeadBandAndStopsAboveIt() {
		probe
			.hold(TEMPERATURE, 20.0)
			.expect(HEATING, true)
			.hold(TEMPERATURE, 21.0)
			.expect(HEATING, true)
			.hold(TEMPERATURE, 21.5)
			.expect(HEATING, false)
			.hold(TEMPERATURE, 21.0)
			.expect(HEATING, false);
	}

	@Test
	void test_ecoModeSwitchesToEcoSetpoint() {
		probe
			.hold(TEMPERATURE, 20.0)
			.expect(HEATING, true)
			.accept(ECO_MODE, "ON")
			.expect(HEATING, false)
			.hold(TEMPERATURE, 16.5)
			.expect(HEATING, true);
	}

	@Test
	void test_newSetpointTakesEffectImmediately() {
		probe
			.hold(TEMPERATURE, 21.0)
			.expect(HEATING, false)
			.accept(COMFORT_TEMPERATURE, "23")
			.expect(HEATING, true);
	}

	@Test
	void test_rejectsEcoNotBelowComfort() {
		probe
			.reject(ECO_TEMPERATURE, "22")
			.expect(ECO_TEMPERATURE, 17.0)
			.reject(COMFORT_TEMPERATURE, "17")
			.expect(COMFORT_TEMPERATURE, 21.0);
	}

	@Test
	void test_heatingShowsStateOfReducer() {
		probe
			.expectState(Heater.Idle.class)
			.hold(TEMPERATURE, 20.0)
			.expectState(Heater.Heating.class)
			.expect(HEATING, true);
	}

	@Test
	void test_rejectsCommandsToHeatingIndicator() {
		probe
			.reject(HEATING, "ON")
			.expect(HEATING, false);
	}
}
