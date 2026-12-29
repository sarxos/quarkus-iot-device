package com.github.sarxos.ha.examples.barrelguardian;

import static com.github.sarxos.ha.examples.barrelguardian.BarrelGuardianMeta.Entities.LIQUID_LEVEL;
import static com.github.sarxos.ha.examples.barrelguardian.BarrelGuardianMeta.Entities.LOWER_LEVEL;
import static com.github.sarxos.ha.examples.barrelguardian.BarrelGuardianMeta.Entities.MAX_PUMP_TIME;
import static com.github.sarxos.ha.examples.barrelguardian.BarrelGuardianMeta.Entities.PUMP;
import static com.github.sarxos.ha.examples.barrelguardian.BarrelGuardianMeta.Entities.PUMP_TRIPPED;
import static com.github.sarxos.ha.examples.barrelguardian.BarrelGuardianMeta.Entities.UPPER_LEVEL;
import static java.time.Duration.ofSeconds;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;


/**
 * The whole device with controlled time: 300 seconds of pump runtime take milliseconds.
 */
@QuarkusTest
class PumpSafetyTest {

	@Inject
	DeviceProbe<BarrelGuardian> probe;

	@BeforeEach
	void reset() {
		probe
			.accept(UPPER_LEVEL, "80")
			.accept(LOWER_LEVEL, "20")
			.accept(MAX_PUMP_TIME, "300")
			.hold(LIQUID_LEVEL, 10.0)
			.tick()
			.expect(PUMP, false)
			.expect(PUMP_TRIPPED, false);
	}

	@Test
	void test_startsAboveUpperAndStopsBelowLower() {
		probe
			.hold(LIQUID_LEVEL, 85.0)
			.tick()
			.expect(PUMP, true)
			.hold(LIQUID_LEVEL, 50.0)
			.tick()
			.expect(PUMP, true)
			.hold(LIQUID_LEVEL, 19.0)
			.tick()
			.expect(PUMP, false);
	}

	@Test
	void test_tripsAfterMaxRuntimeAndStaysOff() {
		probe
			// The pump reacts to the level change immediately, not on the next tick.
			.hold(LIQUID_LEVEL, 85.0)
			.expect(PUMP, true)
			.advance(ofSeconds(299))
			.expect(PUMP, true)
			.advance(ofSeconds(1))
			.expect(PUMP, false)
			.expect(PUMP_TRIPPED, true)
			// Regression. Level is still high, but the pump must not start again.
			.advance(ofSeconds(60))
			.expect(PUMP, false)
			.expect(PUMP_TRIPPED, true);
	}

	@Test
	void test_trippedPumpRefusesManualStart() {
		probe
			.hold(LIQUID_LEVEL, 85.0)
			.tick()
			.advance(ofSeconds(300))
			.expect(PUMP_TRIPPED, true)
			.accept(PUMP, "ON")
			.expect(PUMP, false);
	}

	@Test
	void test_tripResetsWhenLevelDropsBelowLower() {
		probe
			.hold(LIQUID_LEVEL, 85.0)
			.tick()
			.advance(ofSeconds(300))
			.expect(PUMP_TRIPPED, true)
			.hold(LIQUID_LEVEL, 15.0)
			.tick()
			.expect(PUMP_TRIPPED, false)
			.expect(PUMP, false)
			.hold(LIQUID_LEVEL, 85.0)
			.tick()
			.expect(PUMP, true);
	}

	@Test
	void test_manualStartRunsUntilLowerThreshold() {
		probe
			.hold(LIQUID_LEVEL, 50.0)
			.tick()
			.expect(PUMP, false)
			.accept(PUMP, "ON")
			.expect(PUMP, true)
			.advance(ofSeconds(10))
			.expect(PUMP, true)
			.hold(LIQUID_LEVEL, 19.0)
			.tick()
			.expect(PUMP, false);
	}

	@Test
	void test_manualStartIsAlsoLimitedByMaxRuntime() {
		probe
			.hold(LIQUID_LEVEL, 50.0)
			.tick()
			.accept(PUMP, "ON")
			.advance(ofSeconds(300))
			.expect(PUMP, false)
			.expect(PUMP_TRIPPED, true);
	}

	@Test
	void test_shorterMaxRuntimeFromHomeAssistantTakesEffect() {
		probe
			.accept(MAX_PUMP_TIME, "30")
			.hold(LIQUID_LEVEL, 85.0)
			.tick()
			.advance(ofSeconds(30))
			.expect(PUMP_TRIPPED, true);
	}
}
