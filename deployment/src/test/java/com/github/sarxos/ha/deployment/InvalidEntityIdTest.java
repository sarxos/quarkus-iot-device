package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.Computing;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.deployment.errors.InvalidEntityIdException;

import io.quarkus.test.QuarkusExtensionTest;


/**
 * An entity id comes from the field or method name, and it fails the build when it is not made of
 * lower case letters, digits and single underscores. This covers a field with Polish letters, a
 * field with an underscore at the end and a sensor method. A plain name never fails.
 */
class InvalidEntityIdTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Boiler.class))
		.assertException(ModelErrors
			.expectAll(
				InvalidEntityIdException.class,
				"Boiler#ciśnienie has id \"ciśnienie\"",
				"its id is for example \"cisnienie\"",
				"Boiler#pump_ has id \"pump_\"",
				"its id is for example \"pump\"",
				"Boiler#ciepło() has id \"ciepło\"",
				"its id is for example \"cieplo\"")
			.andThen(ModelErrors.expectNone(InvalidEntityIdException.class, "Boiler#heater")));

	@Test
	void test_failsBuild() {
		fail("The build must fail, so this method is never called.");
	}

	@HaDevice(name = "Boiler")
	static class Boiler {

		@Sensor(name = "Pressure")
		State<Double> ciśnienie;

		@Switch(name = "Pump")
		State<Boolean> pump_;

		@Switch(name = "Heater")
		State<Boolean> heater;

		@Computing
		@Sensor(name = "Heat")
		double ciepło() {
			return 0;
		}
	}
}
