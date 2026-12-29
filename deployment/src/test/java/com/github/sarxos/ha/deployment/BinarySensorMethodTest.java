package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.Computing;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * A {@code @BinarySensor} method works like a {@code @Sensor} method: with {@code @Sampling} the
 * framework reads it every period, with {@code @Computing} it computes it from other entities,
 * and a call from code returns the entity state.
 */
class BinarySensorMethodTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(
			Probe.class,
			Barrel.class,
			Reader.class))
		.overrideConfigKey("quarkus.iot-device.tick.enabled", "false");

	/**
	 * Hardware of the test. It counts the reads, so a test sees each IO.
	 */
	@Singleton
	public static class Probe {

		volatile boolean wet;

		volatile double level;

		volatile int reads;

		boolean isWet() {
			reads++;
			return wet;
		}

		double level() {
			reads++;
			return level;
		}
	}

	@HaDevice(
		id = "barrel",
		name = "Barrel")
	static class Barrel {

		@Inject
		Probe probe;

		volatile int fullCalls;

		@Sampling(every = "1s")
		@BinarySensor(name = "Wet")
		boolean wet() {
			return probe.isWet();
		}

		@Sampling(every = "1s")
		@Sensor(name = "Level")
		double level() {
			return probe.level();
		}

		@Computing
		@BinarySensor(name = "Full")
		boolean full() {
			fullCalls++;
			return level() > 50;
		}
	}

	/**
	 * Other bean, calls the binary sensor methods from outside of the device.
	 */
	@Singleton
	public static class Reader {

		@Inject
		Barrel barrel;

		boolean wet() {
			return barrel.wet();
		}

		boolean full() {
			return barrel.full();
		}
	}

	@Inject
	DeviceProbe<Barrel> device;

	@Inject
	Probe probe;

	@Inject
	Barrel barrel;

	@Inject
	Reader reader;

	/**
	 * A binary sensor method with {@code @Sampling} is read on each tick.
	 */
	@Test
	void test_samplingBinarySensorReadsEveryTick() {

		probe.wet = false;
		device.tick();
		device.expect("wet", false);

		probe.wet = true;
		device.tick();
		device.expect("wet", true);
	}

	/**
	 * A binary sensor method with {@code @Computing} is computed again when its input changes.
	 */
	@Test
	void test_computedBinarySensorFollowsInput() {

		probe.level = 10;
		device.tick();
		device.expect("full", false);

		probe.level = 80;
		device.tick();
		device.expect("full", true);
	}

	/**
	 * A call of a binary sensor method from another bean returns the entity state, without IO
	 * and without computing.
	 */
	@Test
	void test_callReturnsEntityState() {

		probe.wet = true;
		probe.level = 90;
		device.tick();

		final var reads = probe.reads;
		final var fullCalls = barrel.fullCalls;

		assertThat(reader.wet()).isTrue();
		assertThat(reader.full()).isTrue();
		assertThat(probe.reads).isEqualTo(reads);
		assertThat(barrel.fullCalls).isEqualTo(fullCalls);
	}
}
