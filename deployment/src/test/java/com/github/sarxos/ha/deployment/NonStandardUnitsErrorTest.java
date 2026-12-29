package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.api.SensorDeviceClass.VOLUME;
import static com.github.sarxos.ha.runtime.ModelConfig.NON_STANDARD_UNITS;
import static org.assertj.core.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.deployment.errors.IncompatibleUnitException;

import io.quarkus.test.QuarkusExtensionTest;


/**
 * The configured units do not turn the check off. A unit that is not among them still fails the
 * build, and the message names the property.
 */
class NonStandardUnitsErrorTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Barrel.class))
		.overrideConfigKey(NON_STANDARD_UNITS, "furlong")
		.assertException(ModelErrors.expect(
			IncompatibleUnitException.class,
			"Barrel#volume",
			"with unit 'cm'",
			NON_STANDARD_UNITS));

	@Test
	void test_failsBuild() {
		fail("The build must fail, so this method is never called.");
	}

	/**
	 * Device with a volume in a unit of length.
	 */
	@HaDevice(name = "Barrel")
	static class Barrel {

		/**
		 * Volume of water, with a wrong unit.
		 */
		@Sensor(
			name = "Volume",
			unit = "cm",
			deviceClass = VOLUME)
		State<Double> volume;
	}
}
