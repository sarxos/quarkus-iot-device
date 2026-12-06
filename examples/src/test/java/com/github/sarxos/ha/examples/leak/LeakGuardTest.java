package com.github.sarxos.ha.examples.leak;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;


/**
 * The safety rules of the leak guard. The leak sensor is held wet to simulate water on the floor.
 */
@QuarkusTest
class LeakGuardTest {

	@Inject
	DeviceProbe<LeakGuard> probe;

	@BeforeEach
	void reset() {
		probe
			.release("leak")
			.accept("water_supply", "ON");
	}

	@AfterEach
	void releaseSensor() {
		probe.release("leak");
	}

	@Test
	void test_dryProbeKeepsWaterFlowing() {
		probe
			.tick()
			.expect("leak", false)
			.expect("water_supply", true);
	}

	@Test
	void test_closesWaterSupplyOnLeak() {
		probe
			.hold("leak", true)
			.expect("water_supply", false);
	}

	@Test
	void test_refusesToOpenWaterSupplyDuringLeak() {
		probe
			.hold("leak", true)
			.reject("water_supply", "ON")
			.expect("water_supply", false);
	}

	@Test
	void test_waterSupplyStaysClosedUntilOpenedByPerson() {
		probe
			.hold("leak", true)
			.release("leak")
			.expect("leak", false)
			.expect("water_supply", false)
			.accept("water_supply", "ON")
			.expect("water_supply", true);
	}
}
