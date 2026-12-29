package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.Source;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * The release of an override reads the source of a sampling entity or a sampling sensor method
 * first. So the value after the release is the current reading, not a reading that is one period
 * old, and not null for an entity that was never read.
 */
class OverrideReleaseTest {

	private static final String LEVEL = "level";

	private static final String TEMPERATURE = "temperature";

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Silo.class, Meter.class, Changes.class))
		.overrideConfigKey("quarkus.iot-device.tick.enabled", "false");

	/**
	 * Source with readings that the test sets.
	 */
	@Singleton
	public static class Meter {

		/**
		 * Reading of the level.
		 */
		volatile double level;

		/**
		 * Reading of the temperature.
		 */
		volatile double temperature;

		/**
		 * Reads the level.
		 *
		 * @return The level that the test set
		 */
		double level() {
			return level;
		}
	}

	/**
	 * Device with a sampling entity and a sampling sensor method, both read every minute, so no
	 * reading happens between the steps of a test.
	 */
	@HaDevice(name = "Silo")
	static class Silo {

		/**
		 * Source of the readings.
		 */
		@Inject
		Meter meter;

		/**
		 * Level of the silo, a sampling entity.
		 */
		@Sampling(every = "1m")
		@Sensor(name = "Level")
		State<Double> level = Source.of(Meter::level);

		/**
		 * Temperature in the silo, a sampling sensor method.
		 *
		 * @return The temperature that the test set
		 */
		@Sampling(every = "1m")
		@Sensor(name = "Temperature")
		double temperature() {
			return meter.temperature;
		}
	}

	/**
	 * Records the changes of the level, to check which values the application saw.
	 */
	@Singleton
	public static class Changes {

		/**
		 * New values of the level, in order.
		 */
		final List<Object> levels = new CopyOnWriteArrayList<>();

		/**
		 * Records a change of the level.
		 *
		 * @param change the change of any entity
		 */
		void onChanged(@Observes final Changed<?> change) {

			final var level = LEVEL.equals(change.entity());

			if (level) {
				levels.add(change.newValue());
			}
		}
	}

	@Inject
	DeviceProbe<Silo> probe;

	@Inject
	Meter meter;

	@Inject
	Changes changes;

	@Test
	void test_releaseOfSamplingEntityShowsFreshReading() {

		meter.level = 10;

		probe
			.tick()
			.expect(LEVEL, 10.0)
			.hold(LEVEL, 5.0);

		meter.level = 42;
		changes.levels.clear();

		probe
			.release(LEVEL)
			.expect(LEVEL, 42.0);

		assertThat(changes.levels).containsExactly(42.0);
	}

	@Test
	void test_releaseOfSensorMethodShowsFreshReading() {

		meter.temperature = 21;

		probe.hold(TEMPERATURE, 30.0);

		meter.temperature = 23;

		probe
			.release(TEMPERATURE)
			.expect(TEMPERATURE, 23.0);
	}
}
