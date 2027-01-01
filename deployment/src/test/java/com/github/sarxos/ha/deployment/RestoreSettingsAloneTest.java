package com.github.sarxos.ha.deployment;

import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.util.concurrent.atomic.AtomicBoolean;

import org.eclipse.microprofile.reactive.messaging.spi.Connector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.Entity;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Reducer;
import com.github.sarxos.ha.api.Reducer.When;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Source;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.QuarkusExtensionTest;
import io.smallrye.reactive.messaging.memory.TestingConnector;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import jakarta.validation.constraints.AssertTrue;


/**
 * The restored values break a rule, but the settings are not the reason. They come back, because the
 * user would otherwise lose all of them. When the settings and the state of the reducer are in
 * conflict, the state wins, because it can remember a failure.
 */
class RestoreSettingsAloneTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root
			.addClasses(
				Basin.class,
				Shaft.class,
				Hall.class,
				PumpState.class,
				PumpState.Idle.class,
				PumpState.Pumping.class,
				PumpState.Tripped.class,
				LeakProbe.class,
				RetainedStates.class)
			.addAsResource(RetainedStates.RESTORE_CONFIG, RetainedStates.CONFIG_RESOURCE));

	/**
	 * The state of a pump.
	 */
	sealed interface PumpState {

		/**
		 * The pump does not run.
		 */
		record Idle() implements PumpState {}

		/**
		 * The pump runs.
		 */
		record Pumping() implements PumpState {}

		/**
		 * The pump stopped after a failure, and stays so.
		 */
		record Tripped() implements PumpState {}
	}

	/**
	 * A basin with a leak that began while the application did not run.
	 */
	@HaDevice(
		id = Basin.ID,
		name = "Basin")
	static class Basin {

		static final String ID = "basin";

		@Numeric(
			name = "Limit",
			max = 100,
			initial = 80)
		State<Double> limit;

		@Sampling(every = "1s")
		@BinarySensor(name = "Leak")
		State<Boolean> leak = Source.of(LeakProbe::isWet);

		@BinarySensor(name = "Pumping")
		@When(PumpState.Pumping.class)
		State<Boolean> pumping;

		@Reducer(
			name = "Pump state",
			initial = PumpState.Idle.class)
		PumpState pumpState(final PumpState pump, @Entity("limit") final double limit) {
			return pump;
		}

		@AssertTrue(message = "No pumping during a leak.")
		boolean isPumpSafe() {
			return !leak.get() || !pumping.get();
		}
	}

	/**
	 * A shaft whose probe gives one false reading, and then works well.
	 */
	@HaDevice(
		id = Shaft.ID,
		name = "Shaft")
	static class Shaft {

		static final String ID = "shaft";

		@Numeric(
			name = "Limit",
			max = 100,
			initial = 80)
		State<Double> limit;

		@Sampling(every = "1s")
		@BinarySensor(name = "Leak")
		State<Boolean> leak = Source.of(LeakProbe::isWetOnce);

		@AssertTrue(message = "The shaft must be dry.")
		boolean isDry() {
			return !leak.get();
		}
	}

	/**
	 * A hall whose pump failed, and its switch is ON.
	 */
	@HaDevice(
		id = Hall.ID,
		name = "Hall")
	static class Hall {

		static final String ID = "hall";

		@Switch(name = "Pump")
		State<Boolean> pump;

		@BinarySensor(name = "Failure")
		@When(PumpState.Tripped.class)
		State<Boolean> failure;

		@Reducer(
			name = "Pump state",
			initial = PumpState.Idle.class)
		PumpState pumpState(final PumpState state, @Entity("pump") final boolean pump) {
			return state;
		}

		@AssertTrue(message = "A failed pump must be off.")
		boolean isPumpSafe() {
			return !failure.get() || !pump.get();
		}
	}

	/**
	 * A probe in the water.
	 */
	@Singleton
	static class LeakProbe {

		private final AtomicBoolean isFirst = new AtomicBoolean(true);

		boolean isWet() {
			return true;
		}

		boolean isWetOnce() {
			return isFirst.getAndSet(false);
		}
	}

	@Inject
	@Connector(TestingConnector.CONNECTOR)
	TestingConnector mqtt;

	@Inject
	DeviceProbe<Basin> basin;

	@Inject
	DeviceProbe<Shaft> shaft;

	@Inject
	DeviceProbe<Hall> hall;

	@Test
	void test_keepsSettingsWhenStateBreaksRule() {

		RetainedStates.deliver(mqtt, Basin.ID, "limit", "70");
		RetainedStates.deliver(mqtt, Basin.ID, "pump_state", stateOf("Pumping"));

		awaitPublished(Basin.ID, "limit");

		basin
			.expect("limit", 70.0)
			.expect("pumping", false)
			.expectState(PumpState.Idle.class);

		assertThat(RetainedStates.published(mqtt, Basin.ID, "limit")).containsOnly("70");
	}

	@Test
	void test_keepsSettingsWhenBadReadingIsGone() {

		RetainedStates.deliver(mqtt, Shaft.ID, "limit", "70");

		awaitPublished(Shaft.ID, "limit");

		shaft.expect("limit", 70.0);
	}

	@Test
	void test_keepsFailureWhenSettingIsInConflict() {

		RetainedStates.deliver(mqtt, Hall.ID, "pump", "ON");
		RetainedStates.deliver(mqtt, Hall.ID, "pump_state", stateOf("Tripped"));

		awaitPublished(Hall.ID, "pump");

		hall
			.expect("pump", false)
			.expect("failure", true)
			.expectState(PumpState.Tripped.class);
	}

	private void awaitPublished(final String deviceId, final String entityId) {
		await()
			.atMost(ofSeconds(5))
			.until(() -> !RetainedStates.published(mqtt, deviceId, entityId).isEmpty());
	}

	private static String stateOf(final String name) {
		return "{\"state\":\"%s\",\"attributes\":{}}".formatted(name);
	}
}
