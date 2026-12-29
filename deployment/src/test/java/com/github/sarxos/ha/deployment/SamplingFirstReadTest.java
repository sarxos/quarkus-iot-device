package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Source;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.runtime.Ticker;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * A sampled binary sensor has no value until its source gives one. OFF before the first read would
 * be a made-up value, and Home Assistant would show it as a real one.
 */
class SamplingFirstReadTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(
			Laptop.class,
			Hardware.class,
			ChangeLog.class))
		.overrideConfigKey("quarkus.iot-device.tick.enabled", "false");

	/**
	 * A laptop that is plugged in, has a full battery and a broken lid sensor.
	 */
	@HaDevice(
		id = "laptop",
		name = "Laptop")
	static class Laptop {

		@Sampling(every = "1s")
		@BinarySensor(name = "Charging")
		State<Boolean> charging = Source.of(Hardware::isCharging);

		@Sampling(every = "1s")
		@BinarySensor(name = "Battery low")
		State<Boolean> batteryLow = Source.of(Hardware::isBatteryLow);

		@Sampling(every = "1s")
		@BinarySensor(name = "Lid open")
		State<Boolean> lidOpen = Source.of(Hardware::isLidOpen);
	}

	/**
	 * Source of all the values.
	 */
	@Singleton
	static class Hardware {

		boolean isCharging() {
			return true;
		}

		boolean isBatteryLow() {
			return false;
		}

		boolean isLidOpen() {
			throw new IllegalStateException("The lid sensor is disconnected");
		}
	}

	/**
	 * Keeps the changes of the binary sensors, in the order in which observers see them.
	 */
	@Singleton
	static class ChangeLog {

		final List<String> changes = new CopyOnWriteArrayList<>();

		void onChange(@Observes final Changed<Boolean> change) {
			changes.add(change.entity() + ": " + change.oldValue() + " -> " + change.newValue());
		}
	}

	@Inject
	Laptop laptop;

	@Inject
	Ticker ticker;

	@Inject
	ChangeLog log;

	@Test
	void test_hasNoValueUntilFirstSuccessfulRead() {

		assertThat(laptop.charging.get()).isNull();
		assertThat(laptop.batteryLow.get()).isNull();
		assertThat(laptop.lidOpen.get()).isNull();

		ticker.fire();

		assertThat(laptop.charging.get()).isTrue();
		assertThat(laptop.batteryLow.get()).isFalse();

		// The read failed, so nobody knows whether the lid is open.

		assertThat(laptop.lidOpen.get()).isNull();

		// The first OFF is a change too. Without it the transports would not publish the value.

		assertThat(log.changes).containsExactlyInAnyOrder(
			"charging: null -> true",
			"battery_low: null -> false");
	}
}
