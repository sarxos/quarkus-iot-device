package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.Computing;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.Source;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.StateUnavailableException;
import com.github.sarxos.ha.api.Tick;
import com.github.sarxos.ha.runtime.DeviceRegistry;
import com.github.sarxos.ha.runtime.Ticker;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.annotation.Priority;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * A tick also comes to a device that waits for its probe, and its observer fails, because the sensor
 * has no value. The framework does its own work first. So the other device gets its samples, its
 * computed sensor is fresh, and the device that waits starts when its probe works.
 */
class TickObserverFailureTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Cellar.class, Attic.class, Probes.class))
		.overrideConfigKey("quarkus.iot-device.tick.enabled", "false");

	/**
	 * A cellar that checks its temperature on every tick.
	 */
	@HaDevice(
		id = "cellar",
		name = "Cellar")
	static class Cellar {

		@Inject
		Probes probes;

		volatile double seen;

		@Sampling(every = "1s")
		@Sensor(name = "Temperature")
		double temperature() {
			return probes.cellar();
		}

		// It wants to be the first of all observers.

		void onTick(@Observes @Priority(1) final Tick tick) {
			seen = temperature();
		}
	}

	/**
	 * An attic that works all the time.
	 */
	@HaDevice(
		id = "attic",
		name = "Attic")
	static class Attic {

		@Sampling(every = "1s")
		@Sensor(name = "Temperature")
		State<Double> temperature = Source.of(Probes::attic);

		@Computing
		@Sensor(name = "Doubled")
		double doubled() {
			return temperature.get() * 2;
		}
	}

	/**
	 * The probes of both devices. A probe without a value is disconnected.
	 */
	@Singleton
	static class Probes {

		volatile Double cellar;

		volatile double attic = 20;

		double cellar() {

			if (cellar == null) {
				throw new IllegalStateException("The probe is disconnected");
			}

			return cellar;
		}

		double attic() {
			return attic;
		}
	}

	@Inject
	DeviceRegistry registry;

	@Inject
	Ticker ticker;

	@Inject
	Cellar cellar;

	@Inject
	Attic attic;

	@Inject
	Probes probes;

	@Test
	void test_otherDevicesWorkWhenTickObserverFails() {

		probes.attic = 25;

		// The caller still hears about the failure.

		assertThatThrownBy(ticker::fire).isInstanceOf(StateUnavailableException.class);

		assertThat(attic.temperature.get()).isEqualTo(25);
		assertThat(attic.doubled()).isEqualTo(50);

		probes.cellar = 8.0;

		ticker.fire();

		assertThat(registry.isReady("cellar")).isTrue();
		assertThat(cellar.seen).isEqualTo(8);
	}
}
