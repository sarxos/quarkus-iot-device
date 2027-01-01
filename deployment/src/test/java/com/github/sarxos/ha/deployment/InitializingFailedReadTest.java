package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.Source;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.runtime.CommandResult;
import com.github.sarxos.ha.runtime.DeviceRegistry;
import com.github.sarxos.ha.runtime.Ticker;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * A heater waits for its water probe, and meanwhile its air probe breaks. When the water probe is
 * back, the heater does not start with the old air temperature. It waits for the air probe too, and
 * reads it on every tick.
 */
class InitializingFailedReadTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Heater.class, Probes.class))
		.overrideConfigKey("quarkus.iot-device.tick.enabled", "false");

	/**
	 * A heater with two probes.
	 */
	@HaDevice(
		id = "heater",
		name = "Heater")
	static class Heater {

		/**
		 * Changes in the order in which the device sees them.
		 */
		final List<String> changes = new CopyOnWriteArrayList<>();

		@Sampling(every = "5m")
		@Sensor(name = "Air")
		State<Double> air = Source.of(Probes::air);

		@Sampling(every = "5m")
		@Sensor(name = "Water")
		State<Double> water = Source.of(Probes::water);

		@Switch(name = "Power")
		State<Boolean> power;

		void onChange(@Observes final Changed<?> change) {
			changes.add(change.entity() + "=" + change.newValue());
		}
	}

	/**
	 * Two probes. A probe without a value is disconnected.
	 */
	@Singleton
	static class Probes {

		volatile Double air = 15.0;

		volatile Double water;

		double air() {
			return read(air);
		}

		double water() {
			return read(water);
		}

		private static double read(final Double value) {

			if (value == null) {
				throw new IllegalStateException("The probe is disconnected");
			}

			return value;
		}
	}

	@Inject
	DeviceRegistry registry;

	@Inject
	Ticker ticker;

	@Inject
	Heater heater;

	@Inject
	Probes probes;

	@Test
	void test_waitsWhenLastReadFails() {

		// The first tick reads all sensors anyway, so the air probe must break later.

		ticker.fire();

		probes.air = null;
		probes.water = 40.0;

		ticker.fire();

		assertThat(heater.changes).isEmpty();
		assertThat(command())
			.isInstanceOfSatisfying(CommandResult.Rejected.class, result -> assertThat(result.reason())
				.contains("heater.air")
				.doesNotContain("heater.water"));

		probes.air = 3.0;

		ticker.fire();

		assertThat(heater.changes).containsExactly("air=3.0", "water=40.0");
		assertThat(command()).isInstanceOf(CommandResult.Accepted.class);
	}

	private CommandResult command() {
		return registry.command(new EntityAddress("heater", "power"), "ON", "test");
	}
}
