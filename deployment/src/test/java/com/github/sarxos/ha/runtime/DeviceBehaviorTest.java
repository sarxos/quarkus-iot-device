package com.github.sarxos.ha.runtime;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.runtime.DeviceMessage.EndRestore;
import com.github.sarxos.ha.runtime.DeviceMessage.RestoreValue;
import com.github.sarxos.ha.runtime.DeviceMessage.SetValue;
import com.github.sarxos.ha.runtime.DeviceMessage.StartDevice;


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
	void test_rejectsOrdersUntilAllValuesCome() {

		final var restoring = new Restoring(DEVICE_ID, List.of(comfort, eco));

		restoring.receive(new StartDevice(), context);

		final var rejected = restoring.receive(order(eco, "22"), context);
		final var first = restoring.receive(new RestoreValue(eco, "16"), context);

		assertThat(rejected.result()).isInstanceOf(CommandResult.Rejected.class);
		assertThat(first.next()).isSameAs(restoring);

		final var last = restoring.receive(new RestoreValue(comfort, "24"), context);

		assertThat(context.calls).isEmpty();
		assertThat(start(last)).isSameAs(Running.INSTANCE);
		assertThat(context.calls).containsExactly(
			"assign [16, 24]",
			"assign []",
			"compute",
			"check rules",
			"check rules");
	}

	@Test
	void test_restoresReceivedValuesWhenRestoreEnds() {

		final var restoring = new Restoring(DEVICE_ID, List.of(comfort, eco));

		restoring.receive(new RestoreValue(eco, "16"), context);

		final var end = restoring.receive(new EndRestore(NOW), context);

		assertThat(start(end)).isSameAs(Running.INSTANCE);
		assertThat(context.calls).contains("assign [16]");
	}

	@Test
	void test_startsOnlyWhenNoValueIsAwaited() {

		final var waiting = new Restoring(DEVICE_ID, List.of(eco));
		final var ready = new Restoring(DEVICE_ID, List.of());

		final var kept = waiting.receive(new StartDevice(), context);
		final var started = ready.receive(new StartDevice(), context);

		assertThat(kept.next()).isSameAs(waiting);
		assertThat(started.next()).isInstanceOf(Initializing.class);
	}

	@Test
	void test_waitsForEndOfStartWithAllValues() {

		final var restoring = new Restoring(DEVICE_ID, List.of(eco));

		// The broker is fast, and the beans that give the sensor values are not ready yet.

		final var kept = restoring.receive(new RestoreValue(eco, "16"), context);
		final var started = restoring.receive(new StartDevice(), context);

		assertThat(kept.next()).isSameAs(restoring);
		assertThat(started.next()).isInstanceOf(Initializing.class);
	}

	@Test
	void test_keepsFirstValueOfEntity() {

		final var restoring = new Restoring(DEVICE_ID, List.of(comfort, eco));

		restoring.receive(new RestoreValue(eco, "16"), context);

		final var second = restoring.receive(new RestoreValue(eco, "18"), context);
		final var end = restoring.receive(new EndRestore(NOW), context);

		start(end);

		assertThat(second.result()).isInstanceOf(CommandResult.Rejected.class);
		assertThat(context.calls).contains("assign [16]");
	}

	@Test
	void test_ignoresValueOfEntityThatIsNotRestored() {

		final var restoring = new Restoring(DEVICE_ID, List.of(comfort, eco));

		final var ignored = restoring.receive(new RestoreValue(power, "ON"), context);

		assertThat(ignored.next()).isSameAs(restoring);
		assertThat(ignored.result()).isInstanceOf(CommandResult.Rejected.class);
		assertThat(context.calls).isEmpty();
	}

	@Test
	void test_startsWhenRulesAreBroken() {

		final var initializing = new Initializing(DEVICE_ID, Map.of());

		context.broken = Optional.of("Eco must be lower than comfort.");

		final var ready = initializing.receive(new StartDevice(), context);

		assertThat(ready.next()).isSameAs(Running.INSTANCE);
	}

	@Test
	void test_waitsForSensorOnlyWhenTicksCome() {

		final var probe = entity("probe", EntityKind.SENSOR);

		probe.resampleWith(Optional::empty);
		context.sensors = List.of(probe);

		final var kept = new Initializing(DEVICE_ID, Map.of()).receive(new StartDevice(), context);

		context.isTicking = false;

		final var ready = new Initializing(DEVICE_ID, Map.of()).receive(new StartDevice(), context);

		assertThat(kept.next()).isInstanceOf(Initializing.class);
		assertThat(ready.next()).isSameAs(Running.INSTANCE);
	}

	@Test
	void test_computesNodesOnlyWhenSensorsAreRead() {

		final var state = reducer();
		final var restoring = new Restoring(DEVICE_ID, List.of());
		final var initializing = new Initializing(DEVICE_ID, Map.of());

		assertThat(restoring.isComputing(eco)).isFalse();
		assertThat(initializing.isComputing(eco)).isFalse();

		initializing.receive(new StartDevice(), context);

		assertThat(initializing.isComputing(eco)).isTrue();
		assertThat(initializing.isComputing(state)).isFalse();
		assertThat(Running.INSTANCE.isComputing(state)).isTrue();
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

	private static EntityState<?> reducer() {

		final var descriptor = EntityDescriptor
			.builder()
			.device(DEVICE)
			.id("state")
			.kind(EntityKind.REDUCER)
			.reduction(new Reduction(Object.class, List.of(), List.of()))
			.build();

		return new EntityState<>(descriptor, null, null, null, () -> NOW);
	}

	/**
	 * Starts the device that ended its restore, like the registry does.
	 *
	 * @param restored the transition from the restore
	 * @return The behavior after the start
	 */
	private DeviceBehavior start(final Transition restored) {
		return restored
			.next()
			.receive(new StartDevice(), context)
			.next();
	}

	/**
	 * Records the registry operations that a behavior calls.
	 */
	private static final class RecordingContext implements DeviceContext {

		private final List<String> calls = new ArrayList<>();

		/**
		 * Messages of the broken rules, empty when the device keeps all of them.
		 */
		private Optional<String> broken = Optional.empty();

		private List<EntityState<?>> sensors = List.of();

		private boolean isTicking = true;

		@Override
		public CommandResult execute(final SetValue order) {

			calls.add("execute " + order.raw());

			return CommandResult.accepted();
		}

		@Override
		public List<EntityState<?>> sensors() {
			return sensors;
		}

		@Override
		public boolean isTicking() {
			return isTicking;
		}

		@Override
		public Optional<String> assign(final Map<EntityState<?>, String> values) {

			calls.add("assign " + values.values());

			return Optional.empty();
		}

		@Override
		public void revert(final Map<EntityState<?>, Object> values) {
			calls.add("revert " + values.size());
		}

		@Override
		public void compute() {
			calls.add("compute");
		}

		@Override
		public Optional<String> findBrokenRules() {

			calls.add("check rules");

			return broken;
		}
	}
}
