package com.github.sarxos.ha.examples.lamp;

import static java.time.Duration.ofHours;
import static java.time.Duration.ofMinutes;
import static java.time.Duration.ofSeconds;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;


/**
 * Commands sent exactly as Home Assistant sends them, and a relay that follows the lamp entity
 * whoever changes it.
 */
@QuarkusTest
class GardenLampTest {

	@Inject
	DeviceProbe<GardenLamp> probe;

	@Inject
	RelaySim relay;

	@BeforeEach
	void reset() {
		probe
			.accept("auto_off", "0")
			.accept("lamp", "OFF");
	}

	@Test
	void test_commandFromHomeAssistantMovesRelay() {

		probe
			.accept("lamp", "ON")
			.expect("lamp", true);

		assertTrue(relay.isClosed());

		probe
			.accept("lamp", "OFF")
			.expect("lamp", false);

		assertFalse(relay.isClosed());
	}

	@Test
	void test_switchesOffAfterAutoOffTime() {

		probe
			.accept("auto_off", "5")
			.accept("lamp", "ON")
			.advance(ofMinutes(5).minus(ofSeconds(1)))
			.expect("lamp", true)
			.advance(ofSeconds(1))
			.expect("lamp", false);

		assertFalse(relay.isClosed());
	}

	@Test
	void test_staysOnWhenAutoOffIsDisabled() {
		probe
			.accept("lamp", "ON")
			.advance(ofHours(1))
			.expect("lamp", true);
	}

	@Test
	void test_rejectsAutoOffOutsideRange() {
		probe
			.reject("auto_off", "300")
			.reject("auto_off", "-5")
			.reject("lamp", "MAYBE")
			.expect("auto_off", 0);
	}
}
