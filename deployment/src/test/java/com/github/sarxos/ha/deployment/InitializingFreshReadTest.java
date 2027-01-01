package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.Computing;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.Source;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.runtime.Ticker;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * A freezer waits for its disconnected probe. One of its sensors already has a value, which says that
 * the probe is broken. When the probe is back, the freezer reads this sensor again before it starts,
 * although the period of the sensor is not over. With the old value the freezer would raise a false
 * alarm.
 */
class InitializingFreshReadTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Freezer.class, Probe.class))
		.overrideConfigKey("quarkus.iot-device.tick.enabled", "false");

	/**
	 * A freezer that raises the alarm when its probe is broken.
	 */
	@HaDevice(
		id = "freezer",
		name = "Freezer")
	static class Freezer {

		/**
		 * Changes in the order in which the device sees them.
		 */
		final List<String> changes = new CopyOnWriteArrayList<>();

		@Sampling(every = "10s")
		@Sensor(name = "Temperature")
		State<Double> temperature = Source.of(Probe::temperature);

		@Sampling(every = "10s")
		@BinarySensor(name = "Broken")
		State<Boolean> broken = Source.of(Probe::isBroken);

		@Computing
		@BinarySensor(name = "Alarm")
		boolean alarm() {
			return broken.get();
		}

		void onChange(@Observes final Changed<?> change) {
			changes.add(change.entity() + "=" + change.newValue());
		}
	}

	/**
	 * A probe that is disconnected at first.
	 */
	@Singleton
	static class Probe {

		volatile boolean isBroken = true;

		double temperature() {

			if (isBroken) {
				throw new IllegalStateException("The probe is disconnected");
			}

			return -18;
		}

		boolean isBroken() {
			return isBroken;
		}
	}

	@Inject
	Ticker ticker;

	@Inject
	Freezer freezer;

	@Inject
	Probe probe;

	@Test
	void test_startsWithFreshValues() {

		// The first tick reads all sensors anyway, so the probe must come back later.

		ticker.fire();
		ticker.fire();

		assertThat(freezer.broken.get()).isTrue();
		assertThat(freezer.changes).isEmpty();

		probe.isBroken = false;

		// The third tick is in the period of no sensor.

		ticker.fire();

		assertThat(freezer.changes)
			.containsExactlyInAnyOrder("temperature=-18.0", "broken=false", "alarm=false");
	}
}
