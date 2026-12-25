package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;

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
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.runtime.DeviceModel;
import com.github.sarxos.ha.runtime.DeviceRegistry;
import com.github.sarxos.ha.runtime.EntityKind;
import com.github.sarxos.ha.runtime.ReducerArgument.Current;
import com.github.sarxos.ha.runtime.ReducerArgument.Input;
import com.github.sarxos.ha.runtime.ReducerEvaluator;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * A reducer without time and without commands. The framework runs it after each change of an
 * input, keeps the result as the state of the device, sets the {@code @When} entities from the
 * state and fires typed changes of the state.
 *
 * @author Bartosz Firyn (sarxos)
 */
class ReducerTest {

	private static final EntityAddress LEVEL = new EntityAddress("tank", "level");
	private static final EntityAddress LABEL = new EntityAddress("tank", "label");
	private static final EntityAddress PUMPING = new EntityAddress("tank", "pumping");
	private static final EntityAddress STOPPED = new EntityAddress("tank", "stopped");
	private static final EntityAddress BIN_LEVEL = new EntityAddress("bin", "level");

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(
			Pump.class,
			Pump.Off.class,
			Pump.On.class,
			Tank.class,
			Well.class,
			Bin.class,
			PumpWatcher.class))
		.setLogRecordPredicate(record -> ReducerEvaluator.class
			.getName()
			.equals(record.getLoggerName()))
		.assertLogRecords(records -> assertThat(records)
			.filteredOn(record -> record
				.getMessage()
				.contains("in its body"))
			.singleElement()
			.satisfies(record -> {
				assertThat(record.getLevel()).isEqualTo(Level.WARNING);
				assertThat(record.getMessage()).contains("Reducer bin.pump_state read entity bin.limit in its body");
				assertThat(record.getMessage()).contains("@Entity(\"limit\")");
			}));

	@Inject
	DeviceRegistry registry;

	@Inject
	DeviceModel model;

	@Inject
	ReducerEvaluator reducers;

	@Inject
	PumpWatcher watcher;

	@BeforeEach
	void reset() {
		set(LEVEL, 0.0);
		set(LABEL, null);
		watcher.clear();
	}

	@Test
	void test_describesReducer() {

		final var reducer = model.entity(new EntityAddress("tank", "pump_state"));
		final var reduction = reducer.reduction();

		assertThat(reducer.kind()).isEqualTo(EntityKind.REDUCER);
		assertThat(reducer.name()).isEqualTo("Pump state");
		assertThat(reducer.valueType()).isEqualTo(Pump.class);
		assertThat(reduction.initial()).isEqualTo(Pump.Off.class);
		assertThat(reduction.arguments()).containsExactly(
			new Current(),
			new Input("level", true),
			new Input("label", false));
		assertThat(reduction.isTimed()).isFalse();
	}

	@Test
	void test_describesWhenEntities() {

		final var pumping = model.entity(new EntityAddress("tank", "pumping"));

		assertThat(pumping.when()).isEqualTo(Pump.On.class);
		assertThat(pumping.isOnIn(new Pump.On(null))).isTrue();
		assertThat(pumping.isOnIn(new Pump.Off())).isFalse();
	}

	@Test
	void test_stepsAfterInputChange() {

		set(LEVEL, 85.0);

		assertThat(reducers.stateOf("tank")).contains(new Pump.On(null));
		assertThat(value(PUMPING)).isEqualTo(true);
		assertThat(value(STOPPED)).isEqualTo(false);

		set(LEVEL, 30.0);

		assertThat(reducers.stateOf("tank")).contains(new Pump.Off());
		assertThat(value(PUMPING)).isEqualTo(false);
		assertThat(value(STOPPED)).isEqualTo(true);
	}

	@Test
	void test_givesNullToBoxedInput() {

		set(LEVEL, 85.0);

		assertThat(reducers.stateOf("tank")).contains(new Pump.On(null));

		set(LABEL, "main");

		assertThat(reducers.stateOf("tank")).contains(new Pump.On("main"));
	}

	@Test
	void test_waitsForRequiredInput() {

		// The well has no level yet, so the reducer never ran and the state is the initial one.

		assertThat(reducers.stateOf("well")).contains(new Pump.Off());
	}

	@Test
	void test_firesTypedChangesOfState() {

		set(LEVEL, 85.0);
		set(LEVEL, 30.0);

		assertThat(watcher.changes())
			.extracting(Changed::newValue)
			.containsExactly(new Pump.On(null), new Pump.Off());
	}

	@Test
	void test_readsOutsideParametersAreReported() {

		set(BIN_LEVEL, 85.0);

		assertThat(reducers.stateOf("bin")).contains(new Pump.On(null));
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
	 * The state of a pump. A pump that runs knows the label of its tank.
	 */
	sealed interface Pump {

		/**
		 * The pump does not run.
		 */
		record Off() implements Pump {}

		/**
		 * The pump runs.
		 *
		 * @param label the label of the tank, {@code null} when not known
		 */
		record On(String label) implements Pump {}

		/**
		 * Starts the pump above the upper level, stops it below the lower level.
		 *
		 * @param level the liquid level
		 * @param label the label of the tank
		 * @return The next state
		 */
		default Pump next(final double level, final String label) {
			return switch (this) {
				case Off _ when level >= 80 -> new On(label);
				case On _ when level < 50 -> new Off();
				case On _ -> new On(label);
				case Off off -> off;
			};
		}
	}

	/**
	 * A tank with a pump and two entities that show the state of the pump.
	 */
	@HaDevice(
		id = "tank",
		name = "Tank")
	static class Tank {

		@Sensor(name = "Level")
		State<Double> level;

		@Sensor(name = "Label")
		State<String> label;

		@BinarySensor(name = "Pumping")
		@When(Pump.On.class)
		State<Boolean> pumping;

		@BinarySensor(name = "Stopped")
		@When(Pump.Off.class)
		State<Boolean> stopped;

		@Reducer(
			name = "Pump state",
			initial = Pump.Off.class)
		Pump pumpState(
				final Pump pump,
				@Entity("level") final double level,
				@Entity("label") final String label) {

			return pump.next(level, label);
		}
	}

	/**
	 * A well whose level nobody sets.
	 */
	@HaDevice(
		id = "well",
		name = "Well")
	static class Well {

		@Sensor(name = "Level")
		State<Double> level;

		@Reducer(
			name = "Pump state",
			initial = Pump.Off.class)
		Pump pumpState(
				final Pump pump,
				@Entity("level") final double level) {

			return pump.next(level, null);
		}
	}

	/**
	 * A bin whose reducer reads an entity that is not its parameter.
	 */
	@HaDevice(
		id = "bin",
		name = "Bin")
	static class Bin {

		@Sensor(name = "Level")
		State<Double> level;

		@Sensor(name = "Limit")
		State<Double> limit;

		@Reducer(
			name = "Pump state",
			initial = Pump.Off.class)
		Pump pumpState(
				final Pump pump,
				@Entity("level") final double level) {

			limit.get();

			return pump.next(level, null);
		}
	}

	/**
	 * Records the typed changes of the state of the tank.
	 */
	@Singleton
	static class PumpWatcher {

		private final List<Changed<Pump>> changes = new CopyOnWriteArrayList<>();

		void onPump(@Observes @Entity("pump_state") final Changed<Pump> change) {
			if ("tank".equals(change.device())) {
				changes.add(change);
			}
		}

		List<Changed<Pump>> changes() {
			return List.copyOf(changes);
		}

		void clear() {
			changes.clear();
		}
	}
}
