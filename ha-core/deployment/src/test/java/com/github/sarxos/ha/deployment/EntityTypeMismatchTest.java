package com.github.sarxos.ha.deployment;

import static org.junit.jupiter.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.deployment.errors.EntityTypeMismatchException;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.inject.Singleton;


/**
 * A number declared as {@code State<Boolean>} fails the build.
 */
class EntityTypeMismatchTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Heater.class))
		.assertException(ModelErrors.expect(
			EntityTypeMismatchException.class,
			"Heater#target",
			"is declared as State<Boolean>",
			"@Numeric accepts only State<Double>, State<Integer>, State<Long>."));

	@Test
	void test_failsBuild() {
		fail("The build must fail, so this method is never called.");
	}

	@Singleton
	@HaDevice(name = "Heater")
	static class Heater {

		@Numeric(name = "Target")
		State<Boolean> target;
	}
}
