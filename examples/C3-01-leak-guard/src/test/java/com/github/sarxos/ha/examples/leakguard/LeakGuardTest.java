package com.github.sarxos.ha.examples.leakguard;

import static com.github.sarxos.ha.examples.leakguard.LeakGuardMeta.Entities.LEAK;
import static com.github.sarxos.ha.examples.leakguard.LeakGuardMeta.Entities.WATER_SUPPLY;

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
			.release(LEAK)
			.accept(WATER_SUPPLY, "ON");
	}

	@AfterEach
	void releaseSensor() {
		probe.release(LEAK);
	}

	@Test
	void test_dryProbeKeepsWaterFlowing() {
		probe
			.tick()
			.expect(LEAK, false)
			.expect(WATER_SUPPLY, true);
	}

	@Test
	void test_closesWaterSupplyOnLeak() {
		probe
			.hold(LEAK, true)
			.expect(WATER_SUPPLY, false);
	}

	@Test
	void test_refusesToOpenWaterSupplyDuringLeak() {
		probe
			.hold(LEAK, true)
			.reject(WATER_SUPPLY, "ON")
			.expect(WATER_SUPPLY, false);
	}

	@Test
	void test_waterSupplyStaysClosedUntilOpenedByPerson() {
		probe
			.hold(LEAK, true)
			.release(LEAK)
			.expect(LEAK, false)
			.expect(WATER_SUPPLY, false)
			.accept(WATER_SUPPLY, "ON")
			.expect(WATER_SUPPLY, true);
	}
}
