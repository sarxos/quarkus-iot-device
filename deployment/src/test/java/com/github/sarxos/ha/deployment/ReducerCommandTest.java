package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.Entity;
import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Reducer;
import com.github.sarxos.ha.api.Reducer.When;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.runtime.CommandResult;
import com.github.sarxos.ha.runtime.DeviceRegistry;
import com.github.sarxos.ha.runtime.ReducerEvaluator;
import com.github.sarxos.ha.testkit.TestTimeService;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Commands on a {@code @When} switch. The framework tries each command on the reducer first (a
 * trial of the command). It accepts the command when the logic keeps the state the command asks
 * for, and refuses it with a reason when the logic would leave that state at once. A refused
 * command fires no change, so the switch never shows a value that the logic takes back.
 *
 * @author Bartosz Firyn (sarxos)
 */
class ReducerCommandTest {

	private static final EntityAddress RAIN = new EntityAddress("garden", "rain");
	private static final EntityAddress OPEN = new EntityAddress("garden", "open");
	private static final EntityAddress SPARE_OPEN = new EntityAddress("spare", "open");
	private static final EntityAddress SPARE_RAIN = new EntityAddress("spare", "rain");

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(
			Flow.class,
			Flow.Closed.class,
			Flow.Open.class,
			Garden.class,
			Spare.class,
			OpenWatcher.class,
			StateBreaker.class))
		.overrideConfigKey("ha.tick.enabled", "false");

	@Inject
	DeviceRegistry registry;

	@Inject
	ReducerEvaluator reducers;

	@Inject
	TestTimeService time;

	@Inject
	OpenWatcher watcher;

	@Inject
	StateBreaker breaker;

	@BeforeEach
	void reset() {
		set(RAIN, false);
		command(OPEN, "OFF");
		watcher.clear();
	}

	@Test
	void test_acceptsCommandThatLogicKeeps() {

		final var start = time.now();
		final var result = command(OPEN, "ON");

		assertThat(result).isInstanceOf(CommandResult.Accepted.class);
		assertThat(reducers.stateOf("garden")).contains(new Flow.Open(start));
		assertThat(value(OPEN)).isEqualTo(true);
		assertThat(watcher.changes).containsExactly(true);
	}

	@Test
	void test_refusesCommandThatLogicTakesBack() {

		set(RAIN, true);

		final var result = command(OPEN, "ON");

		assertThat(result)
			.isInstanceOfSatisfying(CommandResult.Rejected.class, rejected -> assertThat(rejected.reason())
				.isEqualTo("The device logic would change the state at once from Open to Closed."));

		assertThat(reducers.stateOf("garden")).contains(new Flow.Closed());
		assertThat(value(OPEN)).isEqualTo(false);
		assertThat(watcher.changes).isEmpty();
	}

	@Test
	void test_repeatedCommandKeepsDataOfState() {

		final var start = time.now();

		command(OPEN, "ON");
		time.advance(Duration.ofMinutes(5));
		command(OPEN, "ON");

		assertThat(reducers.stateOf("garden")).contains(new Flow.Open(start));
	}

	@Test
	void test_offGivesInitialState() {

		command(OPEN, "ON");

		final var result = command(OPEN, "OFF");

		assertThat(result).isInstanceOf(CommandResult.Accepted.class);
		assertThat(reducers.stateOf("garden")).contains(new Flow.Closed());
		assertThat(value(OPEN)).isEqualTo(false);
		assertThat(watcher.changes).containsExactly(true, false);
	}

	@Test
	void test_waitingReducerAcceptsCommandAndDecidesLater() {

		final var result = command(SPARE_OPEN, "ON");

		assertThat(result).isInstanceOf(CommandResult.Accepted.class);
		assertThat(value(SPARE_OPEN)).isEqualTo(true);

		set(SPARE_RAIN, true);

		assertThat(reducers.stateOf("spare")).contains(new Flow.Closed());
		assertThat(value(SPARE_OPEN)).isEqualTo(false);
	}

	@Test
	void test_observerOfCommandSeesNewStateAndEntities() {

		final var start = time.now();

		command(OPEN, "ON");

		assertThat(watcher.states).containsExactly(new Flow.Open(start));
		assertThat(watcher.closed).containsExactly(false);
	}

	@Test
	void test_commitsCommandWhenObserverOfStateFails() {

		breaker.broken = true;

		try {
			assertThatThrownBy(() -> command(OPEN, "ON"))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("Broken observer");
		} finally {
			breaker.broken = false;
		}

		assertThat(value(OPEN)).isEqualTo(true);
		assertThat(watcher.changes).containsExactly(true);
	}

	@Test
	void test_refusesSetFromCodeOfDevice() {

		assertThatThrownBy(() -> set(OPEN, true))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("Entity garden.open shows the state of the reducer (@When)");

		assertThat(reducers.stateOf("garden")).contains(new Flow.Closed());
		assertThat(value(OPEN)).isEqualTo(false);
		assertThat(watcher.changes).isEmpty();
	}

	private CommandResult command(final EntityAddress address, final String raw) {
		return registry.command(address, raw, "test");
	}

	private void set(final EntityAddress address, final Object value) {
		registry
			.findEntity(address)
			.orElseThrow()
			.updateRaw(value, "test");
	}

	private Object value(final EntityAddress address) {
		return registry
			.findEntity(address)
			.orElseThrow()
			.get();
	}

	/**
	 * The state of a water valve that closes in the rain.
	 */
	sealed interface Flow {

		/**
		 * The valve is closed.
		 */
		record Closed() implements Flow {}

		/**
		 * The valve is open.
		 *
		 * @param since the time the valve opened
		 */
		record Open(Instant since) implements Flow {}

		/**
		 * Closes the valve in the rain, and otherwise keeps the state.
		 *
		 * @param raining whether it rains now
		 * @return The next state
		 */
		default Flow next(final boolean raining) {
			return raining ? new Closed() : this;
		}
	}

	/**
	 * A garden with a rain sensor and a valve that Home Assistant can open.
	 */
	@HaDevice(
		id = "garden",
		name = "Garden")
	static class Garden {

		@BinarySensor(name = "Rain")
		State<Boolean> rain;

		@Switch(name = "Open")
		@When(Flow.Open.class)
		State<Boolean> open;

		@BinarySensor(name = "Closed")
		@When(Flow.Closed.class)
		State<Boolean> closed;

		@Reducer(
			name = "Flow state",
			initial = Flow.Closed.class)
		Flow flowState(
				final Flow flow,
				@Entity("rain") final boolean raining) {

			return flow.next(raining);
		}
	}

	/**
	 * The same garden, but its rain sensor has no value yet, so the reducer waits.
	 */
	@HaDevice(
		id = "spare",
		name = "Spare")
	static class Spare {

		@BinarySensor(name = "Rain")
		State<Boolean> rain;

		@Switch(name = "Open")
		@When(Flow.Open.class)
		State<Boolean> open;

		@Reducer(
			name = "Flow state",
			initial = Flow.Closed.class)
		Flow flowState(
				final Flow flow,
				@Entity("rain") final boolean raining) {

			return flow.next(raining);
		}
	}

	/**
	 * Records the values of the garden valve switch, and what the observer sees at the same
	 * moment: the reducer state and the other {@code @When} entity.
	 */
	@Singleton
	static class OpenWatcher {

		final List<Boolean> changes = new CopyOnWriteArrayList<>();

		final List<Object> states = new CopyOnWriteArrayList<>();

		final List<Boolean> closed = new CopyOnWriteArrayList<>();

		@Inject
		Garden garden;

		@Inject
		ReducerEvaluator reducers;

		void onOpen(@Observes @Entity("open") final Changed<Boolean> change) {

			if (!"garden".equals(change.device())) {
				return;
			}

			changes.add(change.newValue());
			states.add(reducers.stateOf("garden").orElseThrow());
			closed.add(garden.closed.get());
		}

		void clear() {
			changes.clear();
			states.clear();
			closed.clear();
		}
	}

	/**
	 * Fails on each change of the garden valve state while broken, like an observer with a bug.
	 */
	@Singleton
	static class StateBreaker {

		volatile boolean broken;

		void onState(@Observes @Entity("flow_state") final Changed<Flow> change) {
			if (broken && "garden".equals(change.device())) {
				throw new IllegalStateException("Broken observer of the valve state");
			}
		}
	}
}
