package com.github.sarxos.ha.runtime;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.runtime.DeviceMessage.EndRestore;
import com.github.sarxos.ha.runtime.DeviceMessage.RestoreValue;
import com.github.sarxos.ha.runtime.DeviceMessage.SetValue;


/**
 * Unit tests of the device behaviors, without Quarkus. In the same package as the behaviors,
 * because they are package-private. A recording context stands in for the registry, so the tests
 * see which registry operations a behavior calls, and in which order.
 */
class DeviceBehaviorTest {

	private static final String DEVICE_ID = "boiler";
	private static final String SOURCE = "test";
	private static final Instant NOW = Instant.parse("2026-12-13T12:00:00Z");

	private static final DeviceDescriptor DEVICE = new DeviceDescriptor(
		DEVICE_ID,
		"Boiler",
		null,
		null,
		Object.class);

	private final EntityState<?> comfort = entity("comfort_temperature", EntityKind.NUMERIC);
	private final EntityState<?> eco = entity("eco_temperature", EntityKind.NUMERIC);
	private final EntityState<?> power = entity("power", EntityKind.SWITCH);

	private final RecordingContext context = new RecordingContext();

	@Test
	void test_queuesOrdersUntilAllValuesCome() {

		final var restoring = new Restoring(DEVICE_ID, List.of(comfort, eco));

		final var queued = restoring.receive(order(eco, "22"), context);
		final var first = restoring.receive(new RestoreValue(eco, "16"), context);

		assertThat(queued.result()).isInstanceOf(CommandResult.Queued.class);
		assertThat(first.next()).isSameAs(restoring);
		assertThat(context.calls).isEmpty();

		final var last = restoring.receive(new RestoreValue(comfort, "24"), context);

		assertThat(last.next()).isSameAs(Running.INSTANCE);
		assertThat(context.calls).containsExactly("restore [16, 24]", "execute 22");
	}

	@Test
	void test_restoresReceivedValuesWhenRestoreEnds() {

		final var restoring = new Restoring(DEVICE_ID, List.of(comfort, eco));

		restoring.receive(new RestoreValue(eco, "16"), context);

		final var end = restoring.receive(new EndRestore(NOW), context);

		assertThat(end.next()).isSameAs(Running.INSTANCE);
		assertThat(context.calls).containsExactly("restore [16]");
	}

	@Test
	void test_restoresNothingWithoutValues() {

		final var restoring = new Restoring(DEVICE_ID, List.of(comfort, eco));

		restoring.receive(order(eco, "18"), context);
		restoring.receive(new EndRestore(NOW), context);

		assertThat(context.calls).containsExactly("execute 18");
	}

	@Test
	void test_keepsFirstValueOfEntity() {

		final var restoring = new Restoring(DEVICE_ID, List.of(comfort, eco));

		restoring.receive(new RestoreValue(eco, "16"), context);

		final var second = restoring.receive(new RestoreValue(eco, "18"), context);

		restoring.receive(new EndRestore(NOW), context);

		assertThat(second.result()).isInstanceOf(CommandResult.Rejected.class);
		assertThat(context.calls).containsExactly("restore [16]");
	}

	@Test
	void test_ignoresValueOfEntityThatIsNotRestored() {

		final var restoring = new Restoring(DEVICE_ID, List.of(comfort, eco));

		final var ignored = restoring.receive(new RestoreValue(power, "ON"), context);

		assertThat(ignored.next()).isSameAs(restoring);
		assertThat(ignored.result()).isInstanceOf(CommandResult.Rejected.class);
		assertThat(restoring.isHolding(power)).isFalse();
		assertThat(context.calls).isEmpty();
	}

	@Test
	void test_continuesQueueAfterFailedOrder() {

		final var restoring = new Restoring(DEVICE_ID, List.of(eco));

		context.failing = Set.of("13");

		restoring.receive(order(eco, "13"), context);
		restoring.receive(order(eco, "20"), context);

		final var end = restoring.receive(new EndRestore(NOW), context);

		assertThat(end.next()).isSameAs(Running.INSTANCE);
		assertThat(context.calls).containsExactly("execute 13", "execute 20");
	}

	@Test
	void test_runsWhenRestoreFails() {

		final var restoring = new Restoring(DEVICE_ID, List.of(eco));

		context.isRestoreFailing = true;

		restoring.receive(order(eco, "18"), context);

		final var end = restoring.receive(new RestoreValue(eco, "16"), context);

		assertThat(end.next()).isSameAs(Running.INSTANCE);
		assertThat(context.calls).containsExactly("restore [16]", "execute 18");
	}

	@Test
	void test_replaysOrderThatComesDuringReplay() {

		final var restoring = new Restoring(DEVICE_ID, List.of(eco));

		context.onExecute = order -> {
			if ("18".equals(order.raw())) {
				restoring.receive(order(eco, "19"), context);
			}
		};

		restoring.receive(order(eco, "18"), context);

		final var end = restoring.receive(new EndRestore(NOW), context);

		assertThat(end.next()).isSameAs(Running.INSTANCE);
		assertThat(context.calls).containsExactly("execute 18", "execute 19");
	}

	@Test
	void test_completesEveryQueuedOrder() {

		final var restoring = new Restoring(DEVICE_ID, List.of(eco));

		context.failing = Set.of("18");

		restoring.receive(order(eco, "18"), context);
		restoring.receive(order(eco, "19"), context);

		assertThat(context.completed).isEmpty();

		restoring.receive(new EndRestore(NOW), context);

		assertThat(context.completed)
			.extracting(CommandResult::getClass)
			.map(Class::getSimpleName)
			.containsExactly("Rejected", "Accepted");
	}

	@Test
	void test_holdsEntitiesThatAwaitOrGotValues() {

		final var restoring = new Restoring(DEVICE_ID, List.of(comfort, eco));

		restoring.receive(new RestoreValue(eco, "16"), context);

		assertThat(restoring.isHolding(comfort)).isTrue();
		assertThat(restoring.isHolding(eco)).isTrue();
		assertThat(Running.INSTANCE.isHolding(eco)).isFalse();
	}

	@Test
	void test_runningExecutesOrdersAndIgnoresDirectives() {

		final var running = Running.INSTANCE;

		final var executed = running.receive(order(eco, "18"), context);
		final var lateValue = running.receive(new RestoreValue(eco, "16"), context);
		final var lateEnd = running.receive(new EndRestore(NOW), context);

		assertThat(executed.next()).isSameAs(running);
		assertThat(executed.result()).isInstanceOf(CommandResult.Accepted.class);
		assertThat(lateValue.next()).isSameAs(running);
		assertThat(lateValue.result()).isInstanceOf(CommandResult.Rejected.class);
		assertThat(lateEnd.next()).isSameAs(running);
		assertThat(context.calls).containsExactly("execute 18");
	}

	private static SetValue order(final EntityState<?> state, final String raw) {
		return new SetValue(state.address(), raw, SOURCE);
	}

	private static EntityState<?> entity(final String id, final EntityKind kind) {

		final var descriptor = EntityDescriptor
			.builder()
			.device(DEVICE)
			.id(id)
			.kind(kind)
			.valueType(Double.class)
			.build();

		return new EntityState<>(descriptor, null, null, null, () -> NOW);
	}

	/**
	 * Records the registry operations that a behavior calls.
	 */
	private static final class RecordingContext implements DeviceContext {

		private final List<String> calls = new ArrayList<>();

		/**
		 * Final results of the orders that waited, in the order they came.
		 */
		private final List<CommandResult> completed = new ArrayList<>();

		/**
		 * Raw values whose orders fail with an exception.
		 */
		private Set<String> failing = Set.of();

		/**
		 * True when the restore fails with an error, like a loop of computed sensors.
		 */
		private boolean isRestoreFailing;

		/**
		 * Runs for each order, like a rule that reacts to the change of the order.
		 */
		private Consumer<SetValue> onExecute = order -> {};

		@Override
		public CommandResult execute(final SetValue order) {

			calls.add("execute " + order.raw());
			onExecute.accept(order);

			if (failing.contains(order.raw())) {
				throw new IllegalStateException("The rule failed");
			}

			return CommandResult.accepted();
		}

		@Override
		public void complete(final SetValue order, final CommandResult result) {
			completed.add(result);
		}

		@Override
		public CommandResult restore(final Map<EntityState<?>, String> values) {

			calls.add("restore " + values.values());

			if (isRestoreFailing) {
				throw new StackOverflowError();
			}

			return CommandResult.accepted();
		}
	}
}
