package com.github.sarxos.ha.deployment;

import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;

import org.eclipse.microprofile.reactive.messaging.spi.Connector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.Entity;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Reducer;
import com.github.sarxos.ha.api.Reducer.When;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.api.Transient;
import com.github.sarxos.ha.runtime.CommandResult;
import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.QuarkusExtensionTest;
import io.smallrye.reactive.messaging.memory.TestingConnector;
import jakarta.inject.Inject;
import tools.jackson.databind.ObjectMapper;


/**
 * The state of a reducer comes back from the broker after a restart. Every tank in this test is
 * full from the start, so a reducer that does not wait for its state would start the pump.
 */
class RestoreReducerTest {

	private static final String LIMIT = "limit";
	private static final String PUMP_STATE = "pump_state";
	private static final String PUMPING = "pumping";
	private static final String FAILURE = "failure";

	private static final Instant AT = Instant.parse("2026-12-24T18:00:00Z");
	private static final String TRIPPED = """
		{"state":"Tripped","attributes":{"at":"2026-12-24T18:00:00Z"}}""";

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root
			.addClasses(
				PumpState.class,
				PumpState.Off.class,
				PumpState.Running.class,
				PumpState.Tripped.class,
				Tank.class,
				Cellar.class,
				Garden.class,
				Attic.class,
				Roof.class,
				Yard.class,
				Shed.class,
				Porch.class,
				RetainedStates.class)
			.addAsResource(RetainedStates.RESTORE_CONFIG, RetainedStates.CONFIG_RESOURCE))
		.setLogRecordPredicate(record -> record.getLevel().intValue() >= Level.WARNING.intValue())
		.assertLogRecords(records -> assertThat(records)
			.extracting(record -> record.getMessage().formatted(record.getParameters()))
			.anyMatch(message -> message.contains("device attic") && message.contains("Unknown state Flooded"))
			.anyMatch(message -> message.contains("device roof") && message.contains("Expected JSON with a state")));

	/**
	 * The state of a pump.
	 */
	sealed interface PumpState {

		/**
		 * The pump does not run.
		 */
		record Off() implements PumpState {}

		/**
		 * The pump runs. After a restart it must not run by itself.
		 *
		 * @param since the time of the start
		 */
		@Transient
		record Running(Instant since) implements PumpState {}

		/**
		 * The pump stopped after a failure, and stays so.
		 *
		 * @param at the time of the failure
		 */
		record Tripped(Instant at) implements PumpState {}
	}

	/**
	 * What every tank has. Its level is above the limit from the start.
	 */
	abstract static class Tank {

		/**
		 * Level in percent. It does not come back from the broker, so no test has to deliver it.
		 */
		@Transient
		@Numeric(
			name = "Level",
			max = 100,
			initial = 90)
		State<Double> level;

		/**
		 * The pump starts above this level. A setting, so it comes back from the broker.
		 */
		@Numeric(
			name = "Limit",
			max = 100,
			initial = 80)
		State<Double> limit;

		/**
		 * ON while the pump runs.
		 */
		@Switch(name = "Pumping")
		@When(PumpState.Running.class)
		State<Boolean> pumping;

		/**
		 * ON after a failure.
		 */
		@BinarySensor(name = "Failure")
		@When(PumpState.Tripped.class)
		State<Boolean> failure;

		/**
		 * Starts the pump above the limit.
		 *
		 * @param pump the current state
		 * @param level the level
		 * @param limit the limit
		 * @param now the time of the step
		 * @return The next state
		 */
		@Reducer(
			name = "Pump state",
			initial = PumpState.Off.class)
		PumpState pumpState(
				final PumpState pump,
				@Entity("level") final double level,
				@Entity("limit") final double limit,
				final Instant now) {

			return switch (pump) {
				case PumpState.Off _ when level > limit -> new PumpState.Running(now);
				default -> pump;
			};
		}
	}

	/**
	 * Its pump tripped before the restart.
	 */
	@HaDevice(
		id = "cellar",
		name = "Cellar")
	static class Cellar extends Tank {}

	/**
	 * Its pump ran before the restart.
	 */
	@HaDevice(
		id = "garden",
		name = "Garden")
	static class Garden extends Tank {}

	/**
	 * Its state is no longer in the code.
	 */
	@HaDevice(
		id = "attic",
		name = "Attic")
	static class Attic extends Tank {}

	/**
	 * Its state is not JSON.
	 */
	@HaDevice(
		id = "roof",
		name = "Roof")
	static class Roof extends Tank {}

	/**
	 * Its state is from a version without the time of the failure.
	 */
	@HaDevice(
		id = "yard",
		name = "Yard")
	static class Yard extends Tank {}

	/**
	 * Its limit is outside the range.
	 */
	@HaDevice(
		id = "shed",
		name = "Shed")
	static class Shed extends Tank {}

	/**
	 * A command comes before its state.
	 */
	@HaDevice(
		id = "porch",
		name = "Porch")
	static class Porch extends Tank {}

	@Inject
	@Connector(TestingConnector.CONNECTOR)
	TestingConnector mqtt;

	@Inject
	ObjectMapper mapper;

	@Inject
	DeviceProbe<Cellar> cellar;

	@Inject
	DeviceProbe<Garden> garden;

	@Inject
	DeviceProbe<Attic> attic;

	@Inject
	DeviceProbe<Roof> roof;

	@Inject
	DeviceProbe<Yard> yard;

	@Inject
	DeviceProbe<Shed> shed;

	@Inject
	DeviceProbe<Porch> porch;

	@Test
	void test_trippedPumpStaysTripped() {

		// The level is above the limit, but the reducer waits for its state, also on a tick.

		cellar
			.tick()
			.expectState(PumpState.Off.class)
			.expect(PUMPING, false);

		assertNothingPublished("cellar");

		deliver("cellar", "80", TRIPPED);
		awaitPublished("cellar");

		assertThat(cellar.<PumpState> state()).isEqualTo(new PumpState.Tripped(AT));

		cellar
			.expect(FAILURE, true)
			.expect(PUMPING, false);

		// Home Assistant never saw another state, so no automation saw that the failure is gone.

		assertThat(published("cellar", PUMP_STATE)).containsOnly(TRIPPED);
		assertThat(published("cellar", FAILURE)).containsOnly("ON");
		assertThat(published("cellar", PUMPING)).containsOnly("OFF");
	}

	@Test
	void test_runningPumpDecidesAnew() {

		deliver("garden", "95", """
			{"state":"Running","attributes":{"since":"2026-12-24T18:00:00Z"}}""");
		awaitPublished("garden");

		// The restored limit is above the level, so the pump stays off.

		garden.expectState(PumpState.Off.class);

		garden.command(LIMIT, "70");
		garden.expectState(PumpState.Running.class);

		assertThat(garden.<PumpState> state()).isNotEqualTo(new PumpState.Running(AT));
	}

	@Test
	void test_unknownStateGivesInitialOne() {

		deliver("attic", "95", "{\"state\":\"Flooded\",\"attributes\":{}}");
		awaitPublished("attic");

		attic
			.expect(LIMIT, 95.0)
			.expectState(PumpState.Off.class);
	}

	@Test
	void test_brokenJsonGivesInitialState() {

		deliver("roof", "95", "Tripped");
		awaitPublished("roof");

		roof
			.expect(LIMIT, 95.0)
			.expectState(PumpState.Off.class);
	}

	@Test
	void test_missingComponentIsNull() {

		deliver("yard", "80", "{\"state\":\"Tripped\",\"attributes\":{}}");
		awaitPublished("yard");

		assertThat(yard.<PumpState> state()).isEqualTo(new PumpState.Tripped(null));
	}

	@Test
	void test_rejectedNumberDoesNotLoseState() {

		deliver("shed", "500", TRIPPED);
		awaitPublished("shed");

		shed.expect(LIMIT, 80.0);

		assertThat(shed.<PumpState> state()).isEqualTo(new PumpState.Tripped(AT));
	}

	@Test
	void test_queuedCommandSeesRestoredState() {

		final var queued = porch.command(PUMPING, "OFF");

		assertThat(queued).isInstanceOf(CommandResult.Queued.class);

		deliver("porch", "80", TRIPPED);
		awaitPublished("porch");

		// The switch is already OFF in the restored state, so the command changes nothing. On the
		// initial state it would not either, but then the pump would start in the next step.

		porch.expectState(PumpState.Tripped.class);
	}

	@Test
	void test_describesStateForHomeAssistant() {

		final var payload = RetainedStates
			.publishedTo(mqtt, "homeassistant/sensor/cellar/pump_state/config")
			.getFirst();

		final var config = mapper.readValue(payload, Map.class);

		assertThat(config)
			.containsEntry("name", "Pump state")
			.containsEntry("default_entity_id", "sensor.cellar_pump_state")
			.containsEntry("state_topic", "home/cellar/pump_state/state")
			.containsEntry("value_template", "{{ value_json.state }}")
			.containsEntry("json_attributes_topic", "home/cellar/pump_state/state")
			.containsEntry("json_attributes_template", "{{ value_json.attributes | tojson }}")
			.containsEntry("device_class", "enum")
			.containsEntry("options", List.of("Off", "Running", "Tripped"))
			.containsEntry("entity_category", "diagnostic")
			.doesNotContainKey("command_topic");
	}

	private void deliver(final String deviceId, final String limit, final String state) {
		RetainedStates.deliver(mqtt, deviceId, LIMIT, limit);
		RetainedStates.deliver(mqtt, deviceId, PUMP_STATE, state);
	}

	private void awaitPublished(final String deviceId) {
		await()
			.atMost(ofSeconds(5))
			.until(() -> !published(deviceId, FAILURE).isEmpty());
	}

	private void assertNothingPublished(final String deviceId) {
		assertThat(published(deviceId, PUMP_STATE)).isEmpty();
		assertThat(published(deviceId, PUMPING)).isEmpty();
		assertThat(published(deviceId, FAILURE)).isEmpty();
	}

	private List<String> published(final String deviceId, final String entityId) {
		return RetainedStates.published(mqtt, deviceId, entityId);
	}
}
