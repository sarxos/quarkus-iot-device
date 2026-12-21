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
 * A number with an infinite limit fails the build, because Home Assistant cannot read such a limit.
 */
class InfiniteRangeTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Heater.class))
		.assertException(ModelErrors.expect(
			InvalidRangeException.class,
			"Heater#target",
			"max Infinity"));

	@Test
	void test_failsBuild() {
		fail("The build must fail, so this method is never called.");
	}

	@HaDevice(name = "Heater")
	static class Heater {

		@Numeric(
			name = "Target",
			max = Double.POSITIVE_INFINITY)
		State<Double> target;
	}
}
