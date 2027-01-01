package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.Computing;
import com.github.sarxos.ha.api.Entity;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.Source;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.runtime.DeviceRegistry;
import com.github.sarxos.ha.runtime.Ticker;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * A garage waits for its probe. Meanwhile an observer of another device fails on every tick. The
 * garage still starts when its probe works.
 */
class InitializingForeignObserverTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(
			Attic.class,
			Garage.class,
			Probes.class,
			Mailer.class))
		.overrideConfigKey("quarkus.iot-device.tick.enabled", "false");

	/**
	 * An attic whose temperature always changes.
	 */
	@HaDevice(
		id = "attic",
		name = "Attic")
	static class Attic {

		@Sampling(every = "1s")
		@Sensor(name = "Temperature")
		State<Double> temperature = Source.of(Probes::rising);

		@Computing
		@Sensor(name = "Doubled")
		double doubled() {
			return temperature.get() * 2;
		}
	}

	/**
	 * A garage that waits for its probe.
	 */
	@HaDevice(
		id = "garage",
		name = "Garage")
	static class Garage {

		@Sampling(every = "1s")
		@Sensor(name = "Humidity")
		State<Double> humidity = Source.of(Probes::humidity);

		@Computing
		@Sensor(name = "Dryness")
		double dryness() {
			return 100 - humidity.get();
		}
	}

	/**
	 * The probes of both devices.
	 */
	@Singleton
	static class Probes {

		volatile Double humidity;

		private double temperature;

		double rising() {
			return temperature++;
		}

		Double humidity() {
			return humidity;
		}
	}

	/**
	 * Sends a mail about each temperature, but the mail server does not answer.
	 */
	@Singleton
	static class Mailer {

		void onDoubled(@Observes @Entity("doubled") final Changed<Double> change) {
			throw new IllegalStateException("The mail server does not answer");
		}
	}

	@Inject
	DeviceRegistry registry;

	@Inject
	Ticker ticker;

	@Inject
	Attic attic;

	@Inject
	Garage garage;

	@Inject
	Probes probes;

	@Test
	void test_startsWhenObserverOfOtherDeviceFails() {

		assertThat(registry.isReady("garage")).isFalse();

		probes.humidity = 40.0;

		// The change of the attic comes first, so its computed sensor waits while the garage starts.

		catchThrowable(() -> registry.transaction(() -> {
			attic.temperature.set(70.0);
			ticker.fire();
		}));

		assertThat(registry.isReady("garage")).isTrue();
		assertThat(garage.dryness()).isEqualTo(60);
	}
}
