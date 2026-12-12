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

		ModelErrors
			.expectAll(
				SamplingCallException.class,
				"DirectTank#volume() calls sampling sensor DirectTank#level() (DirectTank#volume() -> DirectTank#level())",
				"HelperTank#volume() calls sampling sensor HelperTank#level() (HelperTank#volume() -> HelperTank#liters() -> HelperTank#level())",
				"LambdaTank#volume() calls sampling sensor LambdaTank#level() (LambdaTank#volume() -> lambda in LambdaTank#volume() -> LambdaTank#level())",
				"Doubled#doubled() calls sampling sensor MixinTank#level() (Doubled#doubled() -> MixinTank#level())")
			.accept(failure);

		final var errors = ModelErrors
			.all(failure)
			.stream()
			.filter(SamplingCallException.class::isInstance)
			.toList();

		assertThat(errors).hasSize(4);
	}
}
