package com.github.sarxos.ha.examples.helloswitch;

import static com.github.sarxos.ha.examples.helloswitch.HelloSwitchMeta.Entities.PARTY_MODE;

import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;


/**
 * Sends the commands that Home Assistant sends when somebody flips the switch.
 */
@QuarkusTest
class HelloSwitchTest {

	@Inject
	DeviceProbe<HelloSwitch> probe;

	@Test
	void test_followsCommands() {
		probe
			.accept(PARTY_MODE, "ON")
			.expect(PARTY_MODE, true)
			.accept(PARTY_MODE, "OFF")
			.expect(PARTY_MODE, false);
	}
}
