package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.deployment.errors.SensorCycleException;

import io.quarkus.test.QuarkusExtensionTest;


/**
 * A sensor method that calls itself fails the build - directly, through a helper method, through
 * another sensor method, in a lambda, and a sampling method that retries a read by calling itself.
 * Two sensor methods that call each other give one error. A helper method with parameters that
 * calls itself does not fail the build.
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
			ValidRecursion.class))
		.assertException(SensorCycleTest::assertErrors);

	/**
	 * Calls itself directly.
	 */
	@HaDevice(name = "Self loop")
	static class SelfLoop {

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

		@Sensor(name = "A")
		double a() {
			return b() + 1;
		}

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

		@Sensor(name = "Value")
		double value() {
			return Optional
				.of(2.0)
				.map(factor -> value() * factor)
				.orElse(0.0);
		}
	}

	/**
	 * A sampling sensor that retries a failed read by calling itself. When the hardware never
	 * answers, the calls never end.
	 */
	@HaDevice(name = "Retry loop")
	static class RetryLoop {

		@Sensor(
			name = "Level",
			every = "10s")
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
	 * Expects one error for each cycle, and no error for the valid recursion.
	 *
	 * @param failure the build failure
	 */
	private static void assertErrors(final Throwable failure) {

		// The last frame of a cycle has the first line of the method body. The frame of a lambda
		// has the line of the instruction that creates the lambda, here the line of of(). The line
		// numbers are the lines of this file, so they change when the devices above move.

		final var self = """
			SensorCycleTest$SelfLoop#value() calls itself:
			\tat com.github.sarxos.ha.deployment.SensorCycleTest$SelfLoop.value(SensorCycleTest.java:48)
			\tat com.github.sarxos.ha.deployment.SensorCycleTest$SelfLoop.value(SensorCycleTest.java:48)""";
		final var helper = """
			SensorCycleTest$HelperLoop#value() calls itself:
			\tat com.github.sarxos.ha.deployment.SensorCycleTest$HelperLoop.value(SensorCycleTest.java:60)
			\tat com.github.sarxos.ha.deployment.SensorCycleTest$HelperLoop.helper(SensorCycleTest.java:64)
			\tat com.github.sarxos.ha.deployment.SensorCycleTest$HelperLoop.value(SensorCycleTest.java:60)""";
		final var pair = """
			SensorCycleTest$PairLoop#a() calls itself:
			\tat com.github.sarxos.ha.deployment.SensorCycleTest$PairLoop.a(SensorCycleTest.java:76)
			\tat com.github.sarxos.ha.deployment.SensorCycleTest$PairLoop.b(SensorCycleTest.java:81)
			\tat com.github.sarxos.ha.deployment.SensorCycleTest$PairLoop.a(SensorCycleTest.java:76)""";
		final var lambda = """
			SensorCycleTest$LambdaLoop#value() calls itself:
			\tat com.github.sarxos.ha.deployment.SensorCycleTest$LambdaLoop.value(SensorCycleTest.java:94)
			\tat com.github.sarxos.ha.deployment.SensorCycleTest$LambdaLoop.lambda$value$0(SensorCycleTest.java:95)
			\tat com.github.sarxos.ha.deployment.SensorCycleTest$LambdaLoop.value(SensorCycleTest.java:93)""";
		final var retry = """
			SensorCycleTest$RetryLoop#level() calls itself:
			\tat com.github.sarxos.ha.deployment.SensorCycleTest$RetryLoop.level(SensorCycleTest.java:114)
			\tat com.github.sarxos.ha.deployment.SensorCycleTest$RetryLoop.level(SensorCycleTest.java:112)""";

		ModelErrors
			.expectAll(SensorCycleException.class, self, helper, pair, lambda, retry)
			.accept(failure);

		final var errors = ModelErrors
			.all(failure)
			.stream()
			.filter(SensorCycleException.class::isInstance)
			.toList();

		assertThat(errors).hasSize(5);
	}
}
