package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.Entity;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Reducer;
import com.github.sarxos.ha.api.Reducer.When;
import com.github.sarxos.ha.api.State;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * The first step of a reducer changes more entities than there are rounds of computation, and the
 * observer of each of them fails. The failures go to the log. They are not a loop, so the
 * application starts.
 */
class InitializingManyFailuresTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(
			Siren.class,
			SirenState.class,
			SirenState.Quiet.class,
			SirenState.Loud.class,
			Mailer.class))
		.overrideConfigKey("quarkus.iot-device.tick.enabled", "false")
		.overrideConfigKey("quarkus.iot-device.computed.max-rounds", "2");

	/**
	 * The state of a siren.
	 */
	sealed interface SirenState {

		/**
		 * The siren is off.
		 */
		record Quiet() implements SirenState {}

		/**
		 * The siren is on.
		 */
		record Loud() implements SirenState {}
	}

	/**
	 * A siren that turns on at once.
	 */
	@HaDevice(
		id = "siren",
		name = "Siren")
	static class Siren {

		@Numeric(
			name = "Volume",
			initial = 50)
		State<Double> volume;

		@BinarySensor(name = "Sound")
		@When(SirenState.Loud.class)
		State<Boolean> sound;

		@BinarySensor(name = "Light")
		@When(SirenState.Loud.class)
		State<Boolean> light;

		@BinarySensor(name = "Alarm")
		@When(SirenState.Loud.class)
		State<Boolean> alarm;

		@Reducer(
			name = "Siren state",
			initial = SirenState.Quiet.class)
		SirenState sirenState(final SirenState siren, @Entity("volume") final double volume) {
			return volume > 0 ? new SirenState.Loud() : siren;
		}
	}

	/**
	 * Sends a mail about each entity that turns on, but the mail server does not answer.
	 */
	@Singleton
	static class Mailer {

		void onChange(@Observes final Changed<Boolean> change) {
			if (change.newValue()) {
				throw new IllegalStateException("The mail server does not answer");
			}
		}
	}

	@Inject
	Siren siren;

	@Test
	void test_startsAfterManyFailures() {
		assertThat(siren.sound.get()).isTrue();
		assertThat(siren.light.get()).isTrue();
		assertThat(siren.alarm.get()).isTrue();
	}
}
