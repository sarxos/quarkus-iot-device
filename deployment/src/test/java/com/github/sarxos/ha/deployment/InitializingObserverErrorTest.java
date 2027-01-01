package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.Entity;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.Source;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.runtime.DeviceReadyEvent;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * An observer of the first value uses a class that is missing. The error goes to the log, like an
 * exception. The device still gets its other changes, and the transports hear that it is ready.
 */
class InitializingObserverErrorTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Pool.class, Display.class, Probe.class))
		.overrideConfigKey("quarkus.iot-device.tick.enabled", "false");

	/**
	 * A pool with two sensors.
	 */
	@HaDevice(
		id = "pool",
		name = "Pool")
	static class Pool {

		/**
		 * Values of the level in the order in which the device sees them.
		 */
		final List<Double> levels = new CopyOnWriteArrayList<>();

		/**
		 * Devices that got ready.
		 */
		final List<String> ready = new CopyOnWriteArrayList<>();

		@Sampling(every = "1s")
		@Sensor(name = "Temperature")
		State<Double> temperature = Source.of(Probe::temperature);

		@Sampling(every = "1s")
		@Sensor(name = "Level")
		State<Double> level = Source.of(Probe::level);

		void onLevel(@Observes @Entity("level") final Changed<Double> change) {
			levels.add(change.newValue());
		}

		void onReady(@Observes final DeviceReadyEvent event) {
			ready.add(event.deviceId());
		}
	}

	/**
	 * Shows the temperature with a library that is not installed.
	 */
	@Singleton
	static class Display {

		void onTemperature(@Observes @Entity("temperature") final Changed<Double> change) {
			throw new NoClassDefFoundError("org/example/Lcd");
		}
	}

	/**
	 * A probe that works.
	 */
	@Singleton
	static class Probe {

		double temperature() {
			return 26;
		}

		double level() {
			return 90;
		}
	}

	@Inject
	Pool pool;

	@Test
	void test_startsWhenObserverThrowsError() {

		assertThat(pool.levels).containsExactly(90.0);
		assertThat(pool.ready).containsExactly("pool");

		// Nothing holds the next change.

		pool.level.set(80.0);

		assertThat(pool.levels).containsExactly(90.0, 80.0);
	}
}
