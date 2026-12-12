package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.deployment.errors.SamplingCallException;

import io.quarkus.test.QuarkusExtensionTest;


/**
 * A computed sensor that calls a sampling sensor method fails the build - a direct call, a call
 * through a helper method, a call in a lambda and a call from a default method of a mixin. A
 * computed sensor that reads a State field and calls a helper without a sampling method does not
 * fail the build.
 */
class SamplingCallTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(
			DirectTank.class,
			HelperTank.class,
			LambdaTank.class,
			Doubled.class,
			MixinTank.class,
			ValidTank.class))
		.assertException(SamplingCallTest::assertErrors);

	/**
	 * Calls a sampling method directly.
	 */
	@HaDevice(name = "Direct tank")
	static class DirectTank {

		@Sensor(
			name = "Level",
			every = "10s")
		double level() {
			return 40;
		}

		@Sensor(name = "Volume")
		double volume() {
			return level() * 2.5;
		}
	}

	/**
	 * Calls a sampling method through a helper method.
	 */
	@HaDevice(name = "Helper tank")
	static class HelperTank {

		@Sensor(
			name = "Level",
			every = "10s")
		double level() {
			return 40;
		}

		@Sensor(name = "Volume")
		double volume() {
			return liters() * 1000;
		}

		double liters() {
			return level() * 2.5;
		}
	}

	/**
	 * Calls a sampling method in a lambda.
	 */
	@HaDevice(name = "Lambda tank")
	static class LambdaTank {

		@Sensor(
			name = "Level",
			every = "10s")
		double level() {
			return 40;
		}

		@Sensor(name = "Volume")
		double volume() {
			return Optional
				.of(2.5)
				.map(factor -> level() * factor)
				.orElse(0.0);
		}
	}

	/**
	 * Mixin with a computed sensor that calls a method of the device.
	 */
	interface Doubled {

		double level();

		@Sensor(name = "Doubled")
		default double doubled() {
			return level() * 2;
		}
	}

	/**
	 * Gets the computed sensor from a mixin, and the mixin calls the sampling method of the device.
	 */
	@HaDevice(name = "Mixin tank")
	static class MixinTank implements Doubled {

		@Override
		@Sensor(
			name = "Level",
			every = "10s")
		public double level() {
			return 40;
		}
	}

	/**
	 * Reads a State field and calls a helper method without a sampling method. This is correct.
	 */
	@HaDevice(name = "Valid tank")
	static class ValidTank {

		@Numeric(name = "Level")
		State<Double> level;

		@Sensor(
			name = "Temperature",
			every = "10s")
		double temperature() {
			return 20;
		}

		@Sensor(name = "Volume")
		double volume() {
			return liters() * 1000;
		}

		double liters() {
			return level.get() * 2.5;
		}
	}

	@Test
	void test_failsBuild() {
		fail("The build must fail, so this method is never called.");
	}

	/**
	 * Expects one error for each wrong tank, and no error for the valid tank.
	 *
	 * @param failure the build failure
	 */
	private static void assertErrors(final Throwable failure) {

		// The frame of a lambda has the line of the instruction that creates the lambda. The
		// compiler gives it the line of the call before it, here the line of of(). The line
		// numbers are the lines of this file, so they change when the devices above move.

		final var direct = """
			SamplingCallTest$DirectTank#volume() calls sampling sensor DirectTank#level():
			\tat com.github.sarxos.ha.deployment.SamplingCallTest$DirectTank.volume(SamplingCallTest.java:54)
			\tat com.github.sarxos.ha.deployment.SamplingCallTest$DirectTank.level(SamplingCallTest.java:49)""";
		final var helper = """
			SamplingCallTest$HelperTank#volume() calls sampling sensor HelperTank#level():
			\tat com.github.sarxos.ha.deployment.SamplingCallTest$HelperTank.volume(SamplingCallTest.java:73)
			\tat com.github.sarxos.ha.deployment.SamplingCallTest$HelperTank.liters(SamplingCallTest.java:77)
			\tat com.github.sarxos.ha.deployment.SamplingCallTest$HelperTank.level(SamplingCallTest.java:68)""";
		final var lambda = """
			SamplingCallTest$LambdaTank#volume() calls sampling sensor LambdaTank#level():
			\tat com.github.sarxos.ha.deployment.SamplingCallTest$LambdaTank.volume(SamplingCallTest.java:97)
			\tat com.github.sarxos.ha.deployment.SamplingCallTest$LambdaTank.lambda$volume$0(SamplingCallTest.java:98)
			\tat com.github.sarxos.ha.deployment.SamplingCallTest$LambdaTank.level(SamplingCallTest.java:91)""";
		final var mixin = """
			SamplingCallTest$Doubled#doubled() calls sampling sensor MixinTank#level():
			\tat com.github.sarxos.ha.deployment.SamplingCallTest$Doubled.doubled(SamplingCallTest.java:112)
			\tat com.github.sarxos.ha.deployment.SamplingCallTest$MixinTank.level(SamplingCallTest.java:127)""";

		ModelErrors
			.expectAll(SamplingCallException.class, direct, helper, lambda, mixin)
			.accept(failure);

		final var errors = ModelErrors
			.all(failure)
			.stream()
			.filter(SamplingCallException.class::isInstance)
			.toList();

		assertThat(errors).hasSize(4);
	}
}
