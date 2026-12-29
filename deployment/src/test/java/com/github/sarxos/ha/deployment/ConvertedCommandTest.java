package com.github.sarxos.ha.deployment;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.NumericDeviceClass;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.inject.Inject;


/**
 * Home Assistant converts the unit of a number with a device class, and the result often has a
 * fraction. A whole number takes such a command rounded. A number without a device class is never
 * converted, so there a fraction is still refused.
 */
class ConvertedCommandTest {

	private static final String LIMIT = "limit";
	private static final String PAUSE = "pause";
	private static final String TARGET = "target";
	private static final String CYCLES = "cycles";

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Boiler.class));

	/**
	 * Device with whole numbers that Home Assistant can convert, and with the ones it cannot.
	 */
	@HaDevice(name = "Boiler")
	static class Boiler {

		/**
		 * Highest temperature, in whole degrees.
		 */
		@Numeric(
			name = "Limit",
			unit = "°C",
			deviceClass = NumericDeviceClass.TEMPERATURE,
			initial = 50)
		State<Integer> limit;

		/**
		 * Time between two heatings, in whole seconds.
		 */
		@Numeric(
			name = "Pause",
			unit = "s",
			deviceClass = NumericDeviceClass.DURATION,
			max = 3600)
		State<Long> pause;

		/**
		 * Wanted temperature, which can have a fraction.
		 */
		@Numeric(
			name = "Target",
			unit = "°C",
			deviceClass = NumericDeviceClass.TEMPERATURE)
		State<Double> target;

		/**
		 * Number of heatings in a day, without a device class.
		 */
		@Numeric(
			name = "Cycles",
			initial = 5)
		State<Integer> cycles;
	}

	@Inject
	DeviceProbe<Boiler> probe;

	/**
	 * The user sets 67 degrees Fahrenheit in Home Assistant.
	 */
	@Test
	void test_roundsConvertedInteger() {
		probe
			.accept(LIMIT, "19.444444444444443")
			.expect(LIMIT, 19);
	}

	@Test
	void test_roundsConvertedLong() {
		probe
			.accept(PAUSE, "1799.9999999999998")
			.expect(PAUSE, 1800L);
	}

	@Test
	void test_keepsFractionOfDouble() {
		probe
			.accept(TARGET, "19.44")
			.expect(TARGET, 19.44);
	}

	@Test
	void test_refusesWrongValues() {
		probe
			.reject(LIMIT, "abc")
			.reject(LIMIT, "100.6")
			.reject(LIMIT, "1e300");
	}

	@Test
	void test_refusesFractionWithoutDeviceClass() {
		probe
			.reject(CYCLES, "2.5")
			.expect(CYCLES, 5);
	}
}
