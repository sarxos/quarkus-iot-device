package com.github.sarxos.ha.deployment;

import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Reducer;
import com.github.sarxos.ha.api.Reducer.When;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.deployment.testutils.TestBroker;

import io.quarkus.test.QuarkusProdModeTest;


/**
 * A production application stops and starts again, with the same broker. The pump tripped in the
 * first run, so it is still tripped in the second one, with the time of the first failure.
 */
class RestartReducerProdTest {

	private static final String PUMP_STATE = "home/well/pump_state/state";
	private static final String FAILURE = "home/well/failure/state";

	/**
	 * Port of the broker. The application knows it from the start.
	 */
	private static final int PORT = TestBroker.freePort();

	@RegisterExtension
	static final QuarkusProdModeTest TEST = new QuarkusProdModeTest()
		.withApplicationRoot(root -> root
			.addClasses(
				Well.class,
				PumpState.class,
				PumpState.Off.class,
				PumpState.Tripped.class))
		.setApplicationName("restart-reducer-prod")
		.setApplicationVersion("1.0")
		.setRuntimeProperties(Map.of(
			"mp.messaging.connector.smallrye-mqtt.host", "127.0.0.1",
			"mp.messaging.connector.smallrye-mqtt.port", String.valueOf(PORT)));

	/**
	 * The state of a pump.
	 */
	sealed interface PumpState {

		/**
		 * The pump does not run.
		 */
		record Off() implements PumpState {}

		/**
		 * The pump stopped after a failure, and stays so.
		 *
		 * @param at the time of the failure
		 */
		record Tripped(Instant at) implements PumpState {}
	}

	/**
	 * A well with a broken pump. It trips in the first step after {@code Off}, so a run that starts
	 * from the initial state gives a new time of the failure.
	 */
	@HaDevice(
		id = "well",
		name = "Well")
	static class Well {

		/**
		 * ON after a failure.
		 */
		@BinarySensor(name = "Failure")
		@When(PumpState.Tripped.class)
		State<Boolean> failure;

		/**
		 * Trips the pump at once.
		 *
		 * @param pump the current state
		 * @param now the time of the step
		 * @return The tripped state
		 */
		@Reducer(
			name = "Pump state",
			initial = PumpState.Off.class)
		PumpState pumpState(final PumpState pump, final Instant now) {
			return switch (pump) {
				case PumpState.Off _ -> new PumpState.Tripped(now);
				case PumpState.Tripped tripped -> tripped;
			};
		}
	}

	/**
	 * Stops the application, which the test starts itself, because the broker must run first.
	 */
	@AfterEach
	void stop() {
		TEST.stop();
	}

	@Test
	void test_trippedPumpStaysTrippedAfterRestart() throws Exception {

		try (final var broker = TestBroker.start(PORT)) {

			final var first = run(broker);
			final var second = run(broker);

			// Each run publishes the state once the device is ready, and never the initial state.
			// The second run has the messages of both, so the time of the failure is the same.

			assertThat(first).isNotEmpty();
			assertThat(first.getFirst()).startsWith("{\"state\":\"Tripped\",\"attributes\":{\"at\":\"20");
			assertThat(second)
				.hasSizeGreaterThan(first.size())
				.containsOnly(first.getFirst());
			assertThat(broker.publishedTo(FAILURE)).containsOnly("ON");
		}
	}

	/**
	 * Starts the application, waits until it publishes the state of the pump, and stops it.
	 *
	 * @param broker the broker
	 * @return Published states of the pump, also from the runs before
	 */
	private static List<String> run(final TestBroker broker) {

		final var before = broker
			.publishedTo(PUMP_STATE)
			.size();

		TEST.start();

		await()
			.atMost(ofSeconds(20))
			.until(() -> broker.publishedTo(PUMP_STATE).size() > before);

		TEST.stop();

		return broker.publishedTo(PUMP_STATE);
	}
}
