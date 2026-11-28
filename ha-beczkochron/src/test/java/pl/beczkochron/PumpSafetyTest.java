package pl.beczkochron;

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
	DeviceProbe<Beczkochron> probe;

	@BeforeEach
	void reset() {
		probe
			.accept("upper_level", "80")
			.accept("lower_level", "20")
			.accept("max_pump_time", "300")
			.hold("liquid_level", 10.0)
			.tick()
			.expect("pump", false)
			.expect("pump_tripped", false);
	}

	@Test
	void test_startsAboveUpperAndStopsBelowLower() {
		probe
			.hold("liquid_level", 85.0)
			.tick()
			.expect("pump", true)
			.hold("liquid_level", 50.0)
			.tick()
			.expect("pump", true)
			.hold("liquid_level", 19.0)
			.tick()
			.expect("pump", false);
	}

	@Test
	void test_tripsAfterMaxRuntimeAndStaysOff() {
		probe
			// The pump reacts to the level change immediately, not on the next tick.
			.hold("liquid_level", 85.0)
			.expect("pump", true)
			.advance(ofSeconds(299))
			.expect("pump", true)
			.advance(ofSeconds(1))
			.expect("pump", false)
			.expect("pump_tripped", true)
			// Regression. Level is still high, but the pump must not start again.
			.advance(ofSeconds(60))
			.expect("pump", false)
			.expect("pump_tripped", true);
	}

	@Test
	void test_trippedPumpRefusesManualStart() {
		probe
			.hold("liquid_level", 85.0)
			.tick()
			.advance(ofSeconds(300))
			.expect("pump_tripped", true)
			.accept("pump", "ON")
			.expect("pump", false);
	}

	@Test
	void test_tripResetsWhenLevelDropsBelowLower() {
		probe
			.hold("liquid_level", 85.0)
			.tick()
			.advance(ofSeconds(300))
			.expect("pump_tripped", true)
			.hold("liquid_level", 15.0)
			.tick()
			.expect("pump_tripped", false)
			.expect("pump", false)
			.hold("liquid_level", 85.0)
			.tick()
			.expect("pump", true);
	}

	@Test
	void test_manualStartRunsUntilLowerThreshold() {
		probe
			.hold("liquid_level", 50.0)
			.tick()
			.expect("pump", false)
			.accept("pump", "ON")
			.expect("pump", true)
			.advance(ofSeconds(10))
			.expect("pump", true)
			.hold("liquid_level", 19.0)
			.tick()
			.expect("pump", false);
	}

	@Test
	void test_manualStartIsAlsoLimitedByMaxRuntime() {
		probe
			.hold("liquid_level", 50.0)
			.tick()
			.accept("pump", "ON")
			.advance(ofSeconds(300))
			.expect("pump", false)
			.expect("pump_tripped", true);
	}

	@Test
	void test_shorterMaxRuntimeFromHomeAssistantTakesEffect() {
		probe
			.accept("max_pump_time", "30")
			.hold("liquid_level", 85.0)
			.tick()
			.advance(ofSeconds(30))
			.expect("pump_tripped", true);
	}
}
