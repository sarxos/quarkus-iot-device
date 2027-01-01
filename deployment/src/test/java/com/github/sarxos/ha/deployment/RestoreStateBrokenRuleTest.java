package com.github.sarxos.ha.deployment;

import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.eclipse.microprofile.reactive.messaging.spi.Connector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.Entity;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Reducer;
import com.github.sarxos.ha.api.Reducer.When;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.Source;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.QuarkusExtensionTest;
import io.smallrye.reactive.messaging.memory.TestingConnector;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import jakarta.validation.constraints.AssertTrue;


/**
 * A reading breaks a rule at the start. The rule is broken with the restored settings and with the
 * initial ones, so the settings are not the reason, and they come back. A sensor that uses a setting
 * is read again with the restored one.
 * <p>
 * A setting that breaks its own rule is still rejected. The state of the reducer comes back also
 * then, because the reading breaks the rule without it too. A pump that failed before the restart
 * does not start again.
 */
class RestoreStateBrokenRuleTest {

	private static final String TRIPPED = """
		{"state":"Tripped","attributes":{"at":"2026-12-24T18:00:00Z"}}""";

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root
			.addClasses(
				Well.class,
				Cellar.class,
				PumpState.class,
				PumpState.Running.class,
				PumpState.Tripped.class,
				FloodProbe.class,
				RetainedStates.class)
			.addAsResource(RetainedStates.RESTORE_CONFIG, RetainedStates.CONFIG_RESOURCE));

	/**
	 * The state of a pump.
	 */
	sealed interface PumpState {

		/**
		 * The pump runs.
		 */
		record Running() implements PumpState {}

		/**
		 * The pump stopped after a failure, and stays so.
		 *
		 * @param at the time of the failure
		 */
		record Tripped(Instant at) implements PumpState {}
	}

	/**
	 * A flooded well whose drain is closed.
	 */
	@HaDevice(
		id = Well.ID,
		name = "Well")
	static class Well {

		static final String ID = "well";

		/**
		 * Values of the limit in the order in which the device sees them.
		 */
		final List<Double> limits = new CopyOnWriteArrayList<>();

		@Numeric(
			name = "Limit",
			max = 100,
			initial = 80)
		State<Double> limit;

		@Switch(name = "Drain")
		State<Boolean> drain;

		@Sampling(every = "5m")
		@Sensor(name = "Reserve")
		double reserve() {
			return 100 - limit.get();
		}

		@Sampling(every = "1s")
		@BinarySensor(name = "Flooded")
		State<Boolean> flooded = Source.of(FloodProbe::isFlooded);

		@BinarySensor(name = "Failure")
		@When(PumpState.Tripped.class)
		State<Boolean> failure;

		@Reducer(
			name = "Pump state",
			initial = PumpState.Running.class)
		PumpState pumpState(final PumpState pump, @Entity("limit") final double limit) {
			return pump;
		}

		@AssertTrue(message = "A flooded well needs an open drain.")
		boolean isDrained() {
			return !flooded.get() || drain.get();
		}

		void onLimit(@Observes @Entity("limit") final Changed<Double> change) {

			// The other device has a limit too.

			if (ID.equals(change.device())) {
				limits.add(change.newValue());
			}
		}
	}

	/**
	 * A flooded cellar that does not accept a high limit.
	 */
	@HaDevice(
		id = Cellar.ID,
		name = "Cellar")
	static class Cellar {

		static final String ID = "cellar";

		@Numeric(
			name = "Limit",
			max = 100,
			initial = 50)
		State<Double> limit;

		@Sampling(every = "1s")
		@BinarySensor(name = "Flooded")
		State<Boolean> flooded = Source.of(FloodProbe::isFlooded);

		@BinarySensor(name = "Failure")
		@When(PumpState.Tripped.class)
		State<Boolean> failure;

		@Reducer(
			name = "Pump state",
			initial = PumpState.Running.class)
		PumpState pumpState(final PumpState pump, @Entity("limit") final double limit) {
			return pump;
		}

		@AssertTrue(message = "A cellar must be dry.")
		boolean isDry() {
			return !flooded.get();
		}

		@AssertTrue(message = "The limit is too high.")
		boolean isLimitSafe() {
			return limit.get() <= 60;
		}
	}

	/**
	 * A probe in the water.
	 */
	@Singleton
	static class FloodProbe {

		boolean isFlooded() {
			return true;
		}
	}

	@Inject
	@Connector(TestingConnector.CONNECTOR)
	TestingConnector mqtt;

	@Inject
	DeviceProbe<Well> well;

	@Inject
	DeviceProbe<Cellar> cellar;

	@Inject
	Well device;

	@Test
	void test_restoresSettingsWhenReadingBreaksRule() {

		RetainedStates.deliver(mqtt, Well.ID, "limit", "70");
		RetainedStates.deliver(mqtt, Well.ID, "drain", "OFF");
		RetainedStates.deliver(mqtt, Well.ID, "pump_state", TRIPPED);

		awaitPublished(Well.ID);

		well
			.expect("limit", 70.0)
			.expect("reserve", 30.0)
			.expect("failure", true)
			.expectState(PumpState.Tripped.class);

		// The device sees one change, not the way to the initial value and back.

		assertThat(device.limits).containsExactly(70.0);
		assertThat(RetainedStates.published(mqtt, Well.ID, "limit")).containsOnly("70");
	}

	@Test
	void test_restoresOnlyFailureWhenSettingBreaksRule() {

		RetainedStates.deliver(mqtt, Cellar.ID, "limit", "70");
		RetainedStates.deliver(mqtt, Cellar.ID, "pump_state", TRIPPED);

		awaitPublished(Cellar.ID);

		cellar
			.expect("limit", 50.0)
			.expect("failure", true)
			.expectState(PumpState.Tripped.class);

		assertThat(RetainedStates.published(mqtt, Cellar.ID, "limit")).containsExactly("50");
	}

	private void awaitPublished(final String deviceId) {
		await()
			.atMost(ofSeconds(5))
			.until(() -> !RetainedStates.published(mqtt, deviceId, "limit").isEmpty());
	}
}
