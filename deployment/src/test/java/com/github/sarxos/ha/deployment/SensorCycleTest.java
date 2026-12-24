package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.Computing;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.deployment.errors.SensorCycleException;

import io.quarkus.test.QuarkusExtensionTest;


/**
 * Two or more sensor methods that call each other fail the build, with one error per cycle. A call
 * of a sensor method returns the value of its entity, so a sensor method that calls only itself is
 * no cycle: directly, through a helper method, in a lambda, or a sampling method that retries a
 * read by calling itself. It gets its previous value. A helper method with parameters that calls
 * itself does not fail the build either.
 */
class SensorCycleTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(
			SelfLoop.class,
			HelperLoop.class,
			PairLoop.class,
			LambdaLoop.class,
			RetryLoop.class,
			TripleLoop.class,
			ValidRecursion.class))
		.assertException(SensorCycleTest::assertErrors);

	/**
	 * Calls itself directly.
	 */
	@HaDevice(name = "Self loop")
	static class SelfLoop {

		@Computing
		@Sensor(name = "Value")
		double value() {
			return value() + 1;
		}
	}

	/**
	 * Calls itself through a helper method.
	 */
	@HaDevice(name = "Helper loop")
	static class HelperLoop {

		@Computing
		@Sensor(name = "Value")
		double value() {
			return helper();
		}

		double helper() {
			return value() * 2;
		}
	}

	/**
	 * Two computed sensors that call each other. This is one cycle, so one error.
	 */
	@HaDevice(name = "Pair loop")
	static class PairLoop {

		@Computing
		@Sensor(name = "A")
		double a() {
			return b() + 1;
		}

		@Computing
		@Sensor(name = "B")
		double b() {
			return a() - 1;
		}
	}

	/**
	 * Calls itself in a lambda.
	 */
	@HaDevice(name = "Lambda loop")
	static class LambdaLoop {

		@Computing
		@Sensor(name = "Value")
		double value() {
			return Optional
				.of(2.0)
				.map(factor -> value() * factor)
				.orElse(0.0);
		}
	}

	/**
	 * Three computed sensors in one cycle. This is one cycle, so one error.
	 */
	@HaDevice(name = "Triple loop")
	static class TripleLoop {

		@Computing
		@Sensor(name = "A")
		double a() {
			return b() + 1;
		}

		@Computing
		@Sensor(name = "B")
		double b() {
			return c() + 1;
		}

		@Computing
		@Sensor(name = "C")
		double c() {
			return a() + 1;
		}
	}

	/**
	 * A sampling sensor that retries a failed read by calling itself. When the hardware never
	 * answers, the calls never end.
	 */
	@HaDevice(name = "Retry loop")
	static class RetryLoop {

		@Sampling(every = "10s")
		@Sensor(name = "Level")
		double level() {
			try {
				return read();
			} catch (final IllegalStateException e) {
				return level();
			}
		}

		double read() {
			throw new IllegalStateException("The hardware does not answer");
		}
	}

	/**
	 * A helper method with a parameter calls itself, and stops when the list is empty. This is
	 * correct.
	 */
	@HaDevice(name = "Valid recursion")
	static class ValidRecursion {

		@Numeric(name = "First")
		State<Double> first;

		@Numeric(name = "Second")
		State<Double> second;

		@Computing
		@Sensor(name = "Total")
		double total() {
			return sum(List.of(first.get(), second.get()));
		}

		double sum(final List<Double> values) {

			if (values.isEmpty()) {
				return 0;
			}

			final var head = values.getFirst();
			final var tail = values.subList(1, values.size());

			return head + sum(tail);
		}
	}

	@Test
	void test_failsBuild() {
		fail("The build must fail, so this method is never called.");
	}

	/**
	 * Expects one error for each cycle of two or more sensor methods, and no error for a sensor
	 * method that calls only itself.
	 *
	 * @param failure the build failure
	 */
	private static void assertErrors(final Throwable failure) {

		// The last frame of a cycle has the first line of the method body. The line numbers are the
		// lines of this file, so they change when the devices above move.

		final var pair = """
			SensorCycleTest$PairLoop#a() reads itself through other sensor methods:
			\tat com.github.sarxos.ha.deployment.SensorCycleTest$PairLoop.a(SensorCycleTest.java:83)
			\tat com.github.sarxos.ha.deployment.SensorCycleTest$PairLoop.b(SensorCycleTest.java:89)
			\tat com.github.sarxos.ha.deployment.SensorCycleTest$PairLoop.a(SensorCycleTest.java:83)""";
		final var triple = """
			SensorCycleTest$TripleLoop#a() reads itself through other sensor methods:
			\tat com.github.sarxos.ha.deployment.SensorCycleTest$TripleLoop.a(SensorCycleTest.java:118)
			\tat com.github.sarxos.ha.deployment.SensorCycleTest$TripleLoop.b(SensorCycleTest.java:124)
			\tat com.github.sarxos.ha.deployment.SensorCycleTest$TripleLoop.c(SensorCycleTest.java:130)
			\tat com.github.sarxos.ha.deployment.SensorCycleTest$TripleLoop.a(SensorCycleTest.java:118)""";

		ModelErrors
			.expectAll(SensorCycleException.class, pair, triple)
			.accept(failure);

		final var errors = ModelErrors
			.all(failure)
			.stream()
			.filter(SensorCycleException.class::isInstance)
			.toList();

		assertThat(errors).hasSize(2);
	}
}
