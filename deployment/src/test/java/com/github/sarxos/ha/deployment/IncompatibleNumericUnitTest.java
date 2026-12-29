package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.api.NumericDeviceClass.TEMPERATURE;
import static org.assertj.core.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.deployment.errors.IncompatibleUnitException;

import io.quarkus.test.QuarkusExtensionTest;


/**
 * A temperature limit in centimetres makes no sense in Home Assistant, so it fails the build.
 */
class IncompatibleNumericUnitTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Heater.class))
		.assertException(ModelErrors.expect(
			IncompatibleUnitException.class,
			"Heater#limit",
			"device class TEMPERATURE, which Home Assistant does not accept with unit 'cm'",
			"°C, K"));

	@Test
	void test_failsBuild() {
		fail("The build must fail, so this method is never called.");
	}

	/**
	 * Device with a limit in a wrong unit.
	 */
	@HaDevice(name = "Heater")
	static class Heater {

		/**
		 * Highest temperature, with a unit of length.
		 */
		@Numeric(
			name = "Limit",
			unit = "cm",
			deviceClass = TEMPERATURE)
		State<Double> limit;
	}
}
