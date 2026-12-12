package pl.beczkochron;

import static pl.beczkochron.BeczkochronMeta.Entities.LIQUID_LEVEL;
import static pl.beczkochron.BeczkochronMeta.Entities.LOWER_LEVEL;
import static pl.beczkochron.BeczkochronMeta.Entities.MAX_PUMP_TIME;
import static pl.beczkochron.BeczkochronMeta.Entities.PUMP;
import static pl.beczkochron.BeczkochronMeta.Entities.UPPER_LEVEL;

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
			.accept(UPPER_LEVEL, "80")
			.accept(LOWER_LEVEL, "20")
			.accept(MAX_PUMP_TIME, "300");
	}

	@Test
	void test_rejectsLowerThresholdAboveUpper() {
		probe
			.reject(LOWER_LEVEL, "90")
			.expect(LOWER_LEVEL, 20.0)
			.reject(UPPER_LEVEL, "10")
			.expect(UPPER_LEVEL, 80.0);
	}

	@Test
	void test_rejectsValuesOutsideRange() {
		probe
			.reject(UPPER_LEVEL, "500")
			.reject(MAX_PUMP_TIME, "0")
			.expect(MAX_PUMP_TIME, 300);
	}

	@Test
	void test_rejectsMalformedValues() {
		probe
			.reject(UPPER_LEVEL, "abc")
			.reject(PUMP, "MAYBE")
			.reject(MAX_PUMP_TIME, "12.5");
	}

	@Test
	void test_acceptsNumbersInHomeAssistantFormat() {
		probe
			.accept(MAX_PUMP_TIME, "120.0")
			.expect(MAX_PUMP_TIME, 120)
			.accept(UPPER_LEVEL, "75.5")
			.expect(UPPER_LEVEL, 75.5);
	}

	@Test
	void test_rejectsUnknownEntity() {
		probe.reject("nonexistent", "1");
	}

	@Test
	void test_overridesReadOnlySensorWhenEnabled() {
		probe
			.accept(LIQUID_LEVEL, "42")
			.expect(LIQUID_LEVEL, 42.0)
			.tick()
			.expect(LIQUID_LEVEL, 42.0)
			.accept(LIQUID_LEVEL, "");
	}
}
