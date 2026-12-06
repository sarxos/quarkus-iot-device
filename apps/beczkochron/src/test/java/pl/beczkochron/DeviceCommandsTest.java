package pl.beczkochron;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;


/**
 * Commands go through parsing, range checks and Bean Validation of the whole device.
 */
@QuarkusTest
class DeviceCommandsTest {

	@Inject
	DeviceProbe<Beczkochron> probe;

	@BeforeEach
	void reset() {
		probe
			.accept("upper_level", "80")
			.accept("lower_level", "20")
			.accept("max_pump_time", "300");
	}

	@Test
	void test_rejectsLowerThresholdAboveUpper() {
		probe
			.reject("lower_level", "90")
			.expect("lower_level", 20.0)
			.reject("upper_level", "10")
			.expect("upper_level", 80.0);
	}

	@Test
	void test_rejectsValuesOutsideRange() {
		probe
			.reject("upper_level", "500")
			.reject("max_pump_time", "0")
			.expect("max_pump_time", 300);
	}

	@Test
	void test_rejectsMalformedValues() {
		probe
			.reject("upper_level", "abc")
			.reject("pump", "MAYBE")
			.reject("max_pump_time", "12.5");
	}

	@Test
	void test_acceptsNumbersInHomeAssistantFormat() {
		probe
			.accept("max_pump_time", "120.0")
			.expect("max_pump_time", 120)
			.accept("upper_level", "75.5")
			.expect("upper_level", 75.5);
	}

	@Test
	void test_rejectsUnknownEntity() {
		probe.reject("nonexistent", "1");
	}

	@Test
	void test_overridesReadOnlySensorWhenEnabled() {
		probe
			.accept("liquid_level", "42")
			.expect("liquid_level", 42.0)
			.tick()
			.expect("liquid_level", 42.0)
			.accept("liquid_level", "");
	}
}
