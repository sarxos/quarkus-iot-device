package com.github.sarxos.ha.examples.helloswitch;

import static com.github.sarxos.ha.examples.helloswitch.HelloSwitchMeta.Entities.PARTY_MODE;

import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.testkit.DeviceProbe;
import com.github.sarxos.ha.testkit.RestartProfile;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;


/**
 * The application starts again after a restart. The MQTT broker remembers that the switch was ON,
 * so the switch is ON again.
 */
@QuarkusTest
@TestProfile(RestartProfile.class)
class HelloSwitchRestartTest {

	@Inject
	DeviceProbe<HelloSwitch> probe;

	@Test
	void test_switchComesBackAfterRestart() {
		probe
			.restore(PARTY_MODE, "ON")
			.expect(PARTY_MODE, true);
	}
}
