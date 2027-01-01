package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.logging.Level;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.Computing;
import com.github.sarxos.ha.api.Entity;
import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Reducer;
import com.github.sarxos.ha.api.Reducer.When;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.Source;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.runtime.CommandResult;
import com.github.sarxos.ha.runtime.DeviceRegistry;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * The probe of a pump reports a leak at the start, so the first step of the reducer changes its
 * state. The observers that send a notification about it fail, because the mail server does not
 * answer. The failures go to the log. The application starts, the pump has all its values, and the
 * other device works.
 */
class InitializingObserverFailureTest {

	private static final String REGISTRY = DeviceRegistry.class.getName();

	private static final EntityAddress LIGHT = new EntityAddress("lamp", "light");

	private static final EntityAddress BYPASS = new EntityAddress("pump", "bypass");

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(
			Pump.class,
			PumpState.class,
			PumpState.Working.class,
			PumpState.Stopped.class,
			Lamp.class,
			Probe.class,
			Mailer.class))
		.overrideConfigKey("quarkus.iot-device.tick.enabled", "false")
		.setLogRecordPredicate(record -> REGISTRY.equals(record.getLoggerName()))
		.assertLogRecords(records -> assertThat(records)
			.filteredOn(record -> Level.SEVERE.intValue() <= record.getLevel().intValue())
			.hasSize(2)
			.allSatisfy(record -> {
				assertThat(record.getParameters()).containsExactly("pump");
				assertThat(record.getThrown()).hasMessage("The mail server does not answer");
			}));

	/**
	 * The state of a pump.
	 */
	sealed interface PumpState {

		/**
		 * The pump works.
		 */
		record Working() implements PumpState {}

		/**
		 * The pump stopped because of a leak.
		 */
		record Stopped() implements PumpState {}
	}

	/**
	 * A pump that stops when there is a leak.
	 */
	@HaDevice(
		id = "pump",
		name = "Pump")
	static class Pump {

		@Sampling(every = "1s")
		@BinarySensor(name = "Leak")
		State<Boolean> leak = Source.of(Probe::isWet);

		@Switch(name = "Bypass")
		State<Boolean> bypass;

		@BinarySensor(name = "Failure")
		@When(PumpState.Stopped.class)
		State<Boolean> failure;

		@Reducer(
			name = "Pump state",
			initial = PumpState.Working.class)
		PumpState pumpState(final PumpState pump, @Entity("leak") final boolean leak) {
			return leak ? new PumpState.Stopped() : pump;
		}

		@Computing
		@Sensor(name = "Failures")
		int failures() {
			return failure.get() ? 1 : 0;
		}
	}

	@HaDevice(
		id = "lamp",
		name = "Lamp")
	static class Lamp {

		@Switch(name = "Light")
		State<Boolean> light;
	}

	/**
	 * A probe in the water.
	 */
	@Singleton
	static class Probe {

		boolean isWet() {
			return true;
		}
	}

	/**
	 * Sends a mail about each change of the pump, but the mail server does not answer.
	 */
	@Singleton
	static class Mailer {

		void onState(@Observes final Changed<PumpState> change) {
			send();
		}

		void onFailure(@Observes @Entity("failure") final Changed<Boolean> change) {
			if (change.newValue()) {
				send();
			}
		}

		private static void send() {
			throw new IllegalStateException("The mail server does not answer");
		}
	}

	@Inject
	DeviceRegistry registry;

	@Inject
	Pump pump;

	@Test
	void test_startsWhenObserversFail() {

		// No tick came yet.

		assertThat(pump.failure.get()).isTrue();
		assertThat(pump.failures()).isEqualTo(1);
		assertThat(command(BYPASS)).isInstanceOf(CommandResult.Accepted.class);
		assertThat(command(LIGHT)).isInstanceOf(CommandResult.Accepted.class);
	}

	private CommandResult command(final EntityAddress address) {
		return registry.command(address, "ON", "test");
	}
}
