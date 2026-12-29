package com.github.sarxos.ha.examples.tankpump;

import static com.github.sarxos.ha.examples.tankpump.TankPumpMeta.Entities.LEVEL;
import static com.github.sarxos.ha.examples.tankpump.TankPumpMeta.Entities.LOWER_LEVEL;
import static com.github.sarxos.ha.examples.tankpump.TankPumpMeta.Entities.MAX_PUMP_TIME;
import static com.github.sarxos.ha.examples.tankpump.TankPumpMeta.Entities.PUMP;
import static com.github.sarxos.ha.examples.tankpump.TankPumpMeta.Entities.PUMP_TRIPPED;
import static com.github.sarxos.ha.examples.tankpump.TankPumpMeta.Entities.UPPER_LEVEL;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.examples.tankpump.Pump.Off;
import com.github.sarxos.ha.examples.tankpump.Pump.Running;
import com.github.sarxos.ha.examples.tankpump.Pump.Tripped;
import com.github.sarxos.ha.runtime.CommandResult.Rejected;
import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;


/**
 * The whole pump: the reducer, the time, the commands and the motor. The level is held at chosen
 * values, so the simulated tank does not interfere.
 */
@QuarkusTest
class TankPumpTest {

	@Inject
	DeviceProbe<TankPump> probe;

	@Inject
	PumpMotorSim motor;

	/**
	 * Brings the pump to rest with the water between the two levels.
	 */
	@BeforeEach
	void reset() {
		probe
			.hold(LEVEL, 50.0)
			.accept(UPPER_LEVEL, "80")
			.accept(LOWER_LEVEL, "20")
			.accept(MAX_PUMP_TIME, "10")
			.accept(PUMP, "OFF")
			.tick()
			.expectState(Off.class)
			.expect(PUMP, false)
			.expect(PUMP_TRIPPED, false);
	}

	@AfterEach
	void releaseLevel() {
		probe.release(LEVEL);
	}

	@Test
	void test_emptiesFullTank() {

		probe
			.hold(LEVEL, 85.0)
			.expectState(Running.class)
			.expect(PUMP, true);

		assertThat(motor.isRunning()).isTrue();

		probe
			.hold(LEVEL, 15.0)
			.expectState(Off.class)
			.expect(PUMP, false);

		assertThat(motor.isRunning()).isFalse();
	}

	@Test
	void test_tripsAfterLongestRun() {

		probe
			.hold(LEVEL, 85.0)
			.expectState(Running.class)
			.advance(Duration.ofMinutes(10))
			.expectState(Tripped.class)
			.expect(PUMP, false)
			.expect(PUMP_TRIPPED, true);

		assertThat(motor.isRunning()).isFalse();
	}

	@Test
	void test_humanStartsTrippedPumpAgain() {
		probe
			.hold(LEVEL, 85.0)
			.advance(Duration.ofMinutes(10))
			.expectState(Tripped.class)
			.accept(PUMP, "ON")
			.expectState(Running.class)
			.expect(PUMP, true)
			.expect(PUMP_TRIPPED, false);
	}

	@Test
	void test_humanSwitchesPumpBetweenLevels() {
		probe
			.accept(PUMP, "ON")
			.expectState(Running.class)
			.accept(PUMP, "OFF")
			.expectState(Off.class)
			.expect(PUMP, false);
	}

	@Test
	void test_refusesStartInEmptyTank() {

		probe.hold(LEVEL, 15.0);

		final var result = probe.command(PUMP, "ON");

		assertThat(result)
			.isInstanceOfSatisfying(Rejected.class, rejected -> assertThat(rejected.reason())
				.isEqualTo("The device logic would change the state at once from Running to Off."));

		probe
			.expectState(Off.class)
			.expect(PUMP, false);

		assertThat(motor.isRunning()).isFalse();
	}

	@Test
	void test_refusesStopInFullTank() {
		probe
			.hold(LEVEL, 85.0)
			.expectState(Running.class)
			.reject(PUMP, "OFF")
			.expectState(Running.class)
			.expect(PUMP, true);
	}
}
