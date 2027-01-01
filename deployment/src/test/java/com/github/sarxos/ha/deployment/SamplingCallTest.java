package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.LogRecord;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.Computing;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.inject.Inject;


/**
 * A computed sensor can call a sampling sensor method - a direct call, a call through a helper
 * method, a call in a lambda and a call from a default method of a mixin. The call returns the
 * last sample, so the computed sensor does no IO, and it is computed again after each new sample.
 * The build forbade such calls before.
 */
class SamplingCallTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(
			DirectTank.class,
			HelperTank.class,
			LambdaTank.class,
			Doubled.class,
			MixinTank.class))
		.overrideConfigKey("quarkus.iot-device.tick.enabled", "false")
		.setLogRecordPredicate(SamplingCallTest::isWarningOfDevice)
		.assertLogRecords(records -> assertThat(records).isEmpty());

	/**
	 * Calls a sampling method directly.
	 */
	@HaDevice(
		id = "direct",
		name = "Direct tank")
	static class DirectTank {

		volatile int levelCalls;

		@Sampling(every = "1s")
		@Sensor(name = "Level")
		double level() {
			levelCalls++;
			return 40;
		}

		@Computing
		@Sensor(name = "Volume")
		double volume() {
			return level() * 2.5;
		}
	}

	/**
	 * Calls a sampling method through a helper method.
	 */
	@HaDevice(
		id = "helper",
		name = "Helper tank")
	static class HelperTank {

		volatile int levelCalls;

		@Sampling(every = "1s")
		@Sensor(name = "Level")
		double level() {
			levelCalls++;
			return 40;
		}

		@Computing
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
	@HaDevice(
		id = "lambda",
		name = "Lambda tank")
	static class LambdaTank {

		volatile int levelCalls;

		@Sampling(every = "1s")
		@Sensor(name = "Level")
		double level() {
			levelCalls++;
			return 40;
		}

		@Computing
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

		@Computing
		@Sensor(name = "Doubled")
		default double doubled() {
			return level() * 2;
		}
	}

	/**
	 * Gets the computed sensor from a mixin, and the mixin calls the sampling method of the device.
	 */
	@HaDevice(
		id = "mixin",
		name = "Mixin tank")
	static class MixinTank implements Doubled {

		volatile int levelCalls;

		@Override
		@Sampling(every = "1s")
		@Sensor(name = "Level")
		public double level() {
			levelCalls++;
			return 40;
		}
	}

	@Inject
	DeviceProbe<DirectTank> direct;

	@Inject
	DeviceProbe<HelperTank> helper;

	@Inject
	DeviceProbe<LambdaTank> lambda;

	@Inject
	DeviceProbe<MixinTank> mixin;

	@Inject
	DirectTank directTank;

	@Inject
	HelperTank helperTank;

	@Inject
	LambdaTank lambdaTank;

	@Inject
	MixinTank mixinTank;

	/**
	 * Selects warnings about the devices. A computed sensor is computed after the first samples, so
	 * the start gives none.
	 *
	 * @param record the log record
	 * @return True for a warning or an error of a class that runs the devices
	 */
	private static boolean isWarningOfDevice(final LogRecord record) {

		final var isWarning = record
			.getLevel()
			.intValue() >= Level.WARNING.intValue();
		final var isOfDevice = record
			.getLoggerName()
			.startsWith("com.github.sarxos.ha.runtime");

		return isWarning && isOfDevice;
	}

	@Test
	void test_computedSensorsReadLastSample() {

		// Each device samples its level at the start and on the first tick, so twice. No computed
		// sensor calls the body of the sampling method.

		direct.tick();

		direct.expect("volume", 100.0);
		helper.expect("volume", 100_000.0);
		lambda.expect("volume", 100.0);
		mixin.expect("doubled", 80.0);

		assertThat(directTank.levelCalls).isEqualTo(2);
		assertThat(helperTank.levelCalls).isEqualTo(2);
		assertThat(lambdaTank.levelCalls).isEqualTo(2);
		assertThat(mixinTank.levelCalls).isEqualTo(2);
	}
}
