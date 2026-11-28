package com.github.sarxos.ha.deployment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.Entity;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.deployment.errors.EntityTypeMismatchException;
import com.github.sarxos.ha.deployment.errors.InvalidRangeException;
import com.github.sarxos.ha.deployment.errors.ModelException;
import com.github.sarxos.ha.deployment.errors.UnknownEntityException;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Singleton;


/**
 * One build reports every problem of the model, not only the first one.
 */
class ManyErrorsTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Heater.class, HeaterController.class))
		.assertException(ManyErrorsTest::assertAllReported);

	@Test
	void test_failsBuild() {
		fail("The build must fail, so this method is never called.");
	}

	private static void assertAllReported(final Throwable failure) {

		final var types = ModelErrors
			.all(failure)
			.stream()
			.map(ModelException::getClass)
			.map(Class::getSimpleName)
			.sorted()
			.toList();

		final var expected = List.of(
			EntityTypeMismatchException.class.getSimpleName(),
			InvalidRangeException.class.getSimpleName(),
			UnknownEntityException.class.getSimpleName());

		assertEquals(expected, types);
	}

	@Singleton
	@HaDevice(name = "Heater")
	static class Heater {

		@Numeric(name = "Power")
		State<Boolean> power;

		@Numeric(
			name = "Target",
			initial = 500)
		State<Double> target;
	}

	@Singleton
	static class HeaterController {

		void onTarget(@Observes @Entity("targett") final Changed<Double> change) {
			// Never called, the build fails.
		}
	}
}
