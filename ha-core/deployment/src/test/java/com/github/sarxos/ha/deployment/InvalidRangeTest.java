package com.github.sarxos.ha.deployment;

import static org.junit.jupiter.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.deployment.errors.InvalidRangeException;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.inject.Singleton;


/**
 * A number whose minimum is above its maximum fails the build.
 */
class InvalidRangeTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Heater.class))
		.assertException(ModelErrors.expect(
			InvalidRangeException.class,
			"Heater#target",
			"min 30.0 greater than max 5.0"));

	@Test
	void test_failsBuild() {
		fail("The build must fail, so this method is never called.");
	}

	@Singleton
	@HaDevice(name = "Heater")
	static class Heater {

		@Numeric(
			name = "Target",
			min = 30,
			max = 5)
		State<Double> target;
	}
}
