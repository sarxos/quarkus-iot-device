package com.github.sarxos.ha.examples.greenhouse;

import static com.github.sarxos.ha.examples.greenhouse.GreenhouseMeta.Entities.FAN;
import static com.github.sarxos.ha.examples.greenhouse.GreenhouseMeta.Entities.MAX_TEMPERATURE;

import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.testkit.DeviceProbe;
import com.github.sarxos.ha.testkit.RestartProfile;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;


/**
 * The maximum temperature comes back after a restart, and the fan follows it at once.
 */
@QuarkusTest
@TestProfile(RestartProfile.class)
class GreenhouseRestartTest {

	@Inject
	DeviceProbe<Greenhouse> probe;

	@Test
	void test_maxTemperatureComesBackAndRunsFan() {

		// The simulated air is never colder than 18 degrees.

		probe
			.restore(MAX_TEMPERATURE, "15")
			.expect(MAX_TEMPERATURE, 15.0)
			.expect(FAN, true);
	}
}
