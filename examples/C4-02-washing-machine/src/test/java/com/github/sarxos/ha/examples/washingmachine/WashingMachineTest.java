package com.github.sarxos.ha.examples.washingmachine;

import static com.github.sarxos.ha.examples.washingmachine.WashingMachineMeta.Entities.LAUNDRY_READY;
import static com.github.sarxos.ha.examples.washingmachine.WashingMachineMeta.Entities.LONGEST_PAUSE;
import static com.github.sarxos.ha.examples.washingmachine.WashingMachineMeta.Entities.POWER;
import static com.github.sarxos.ha.examples.washingmachine.WashingMachineMeta.Entities.STANDBY_POWER;
import static java.time.Duration.ofMinutes;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.examples.washingmachine.Laundry.Pausing;
import com.github.sarxos.ha.examples.washingmachine.Laundry.Ready;
import com.github.sarxos.ha.examples.washingmachine.Laundry.Washing;
import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;


/**
 * One wash from the start to the end, with a break in the middle. The rules alone are in
 * {@link LaundryTest}.
 */
@QuarkusTest
class WashingMachineTest {

	private static final double STANDBY = 1.5;
	private static final double WORKING = 200;

	@Inject
	DeviceProbe<WashingMachine> probe;

	@BeforeEach
	void startWash() {
		probe
			.accept(STANDBY_POWER, "5")
			.accept(LONGEST_PAUSE, "3")
			.hold(POWER, WORKING)
			.expectState(Washing.class);
	}

	@AfterEach
	void releaseMeter() {
		probe.release(POWER);
	}

	@Test
	void test_shortPauseIsNotTheEnd() {
		probe
			.hold(POWER, STANDBY)
			.expectState(Pausing.class)
			.advance(ofMinutes(2))
			.expect(LAUNDRY_READY, false)
			.hold(POWER, WORKING)
			.expectState(Washing.class);
	}

	@Test
	void test_laundryIsReadyAfterLongPause() {
		probe
			.hold(POWER, STANDBY)
			.advance(ofMinutes(3))
			.expectState(Ready.class)
			.expect(LAUNDRY_READY, true);
	}

	@Test
	void test_nextWashClearsReadyLaundry() {
		probe
			.hold(POWER, STANDBY)
			.advance(ofMinutes(3))
			.expect(LAUNDRY_READY, true)
			.hold(POWER, WORKING)
			.expect(LAUNDRY_READY, false);
	}
}
