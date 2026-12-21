package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.deployment.errors.InvalidRangeException;

import io.quarkus.test.QuarkusExtensionTest;


/**
 * A number whose step is not a number fails the build, and the error tells about the step.
 */
class InvalidStepTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Heater.class))
		.assertException(ModelErrors.expect(
			InvalidRangeException.class,
			"Heater#target",
			"step NaN, but the step must be a positive, finite number"));

	@Test
	void test_failsBuild() {
		fail("The build must fail, so this method is never called.");
	}

	@HaDevice(name = "Heater")
	static class Heater {

		@Numeric(
			name = "Target",
			step = Double.NaN)
		State<Double> target;
	}
}
