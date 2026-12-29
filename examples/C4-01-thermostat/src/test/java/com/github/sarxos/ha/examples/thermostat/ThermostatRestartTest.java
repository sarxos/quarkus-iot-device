package com.github.sarxos.ha.examples.thermostat;

import static com.github.sarxos.ha.examples.thermostat.ThermostatMeta.Entities.COMFORT_TEMPERATURE;
import static com.github.sarxos.ha.examples.thermostat.ThermostatMeta.Entities.ECO_MODE;
import static com.github.sarxos.ha.examples.thermostat.ThermostatMeta.Entities.ECO_TEMPERATURE;
import static com.github.sarxos.ha.examples.thermostat.ThermostatMeta.Entities.HEATER_STATE;
import static com.github.sarxos.ha.examples.thermostat.ThermostatMeta.Entities.HYSTERESIS;

import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.testkit.DeviceProbe;
import com.github.sarxos.ha.testkit.RestartProfile;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;


/**
 * The application starts again after a restart, and the broker sends the values it retained. The
 * temperatures and the eco mode are settings, so they come back.
 */
@QuarkusTest
@TestProfile(RestartProfile.class)
class ThermostatRestartTest {

	@Inject
	DeviceProbe<Thermostat> probe;

	@Test
	void test_settingsComeBackAfterRestart() {
		probe
			.restore(COMFORT_TEMPERATURE, "22")
			.restore(ECO_TEMPERATURE, "18")
			.restore(HYSTERESIS, "0.5")
			.restore(HEATER_STATE, "{\"state\":\"Idle\"}")
			.restore(ECO_MODE, "ON")
			.expect(ECO_MODE, true)
			.expect(COMFORT_TEMPERATURE, 22.0)
			.expect(ECO_TEMPERATURE, 18.0);
	}
}
