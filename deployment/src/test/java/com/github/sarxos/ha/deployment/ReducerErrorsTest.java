package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.Computing;
import com.github.sarxos.ha.api.Entity;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Reducer;
import com.github.sarxos.ha.api.Reducer.When;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.deployment.errors.DuplicateEntityException;
import com.github.sarxos.ha.deployment.errors.EntityTypeMismatchException;
import com.github.sarxos.ha.deployment.errors.InvalidReducerException;
import com.github.sarxos.ha.deployment.errors.InvalidWhenException;
import com.github.sarxos.ha.deployment.errors.UnknownEntityException;

import io.quarkus.test.QuarkusExtensionTest;


/**
 * Wrong reducers and wrong {@code @When} stop the build, each with its own message. Each device
 * has one kind of problem, so one build shows all messages.
 */
class ReducerErrorsTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(
			PumpState.class,
			PumpState.Off.class,
			PumpState.On.class,
			PumpState.Running.class,
			TwoReducers.class,
			PrivateReducer.class,
			StaticReducer.class,
			BlankName.class,
			SampledReducer.class,
			ComputedReducer.class,
			NotSealed.class,
			NoCurrentState.class,
			WrongInitial.class,
			NotCreatable.class,
			Inputs.class,
			Outputs.class,
			NoReducer.class,
			Duplicate.class,
			Valve.class,
			Valve.Closed.class,
			Valve.Manual.class,
			Valve.Manual.Open.class,
			Valve.Automatic.class,
			Valve.Automatic.Open.class,
			WrongStates.class))
		.assertException(failure -> {
			ModelErrors
				.expectAll(InvalidReducerException.class,
					"Device two_reducers has 2 reducers",
					"Reducer com.github.sarxos.ha.deployment.ReducerErrorsTest$PrivateReducer#pumpState() is private",
					"Reducer com.github.sarxos.ha.deployment.ReducerErrorsTest$StaticReducer#pumpState() is static",
					"ReducerErrorsTest$BlankName#pumpState() has a blank name",
					"Reducer com.github.sarxos.ha.deployment.ReducerErrorsTest$SampledReducer#pumpState() has @Sampling, but a reducer is not a sensor method",
					"Reducer com.github.sarxos.ha.deployment.ReducerErrorsTest$ComputedReducer#pumpState() has @Computing, but a reducer is not a sensor method",
					"ReducerErrorsTest$NotSealed#pumpState() returns String, which is not a sealed type",
					"The first parameter of reducer com.github.sarxos.ha.deployment.ReducerErrorsTest$NoCurrentState#pumpState()",
					"Initial state String of reducer",
					"Use one of: ReducerErrorsTest.PumpState.Off, ReducerErrorsTest.PumpState.On, ReducerErrorsTest.PumpState.Running",
					"State ReducerErrorsTest.PumpState.Running of reducer",
					"has no constructor without parameters and no constructor with one Instant parameter",
					"The framework cannot fill parameter count of",
					"Parameter own of com.github.sarxos.ha.deployment.ReducerErrorsTest$Inputs#pumpState() reads entity 'pumping', which the reducer itself sets",
					"Parameter state of com.github.sarxos.ha.deployment.ReducerErrorsTest$Inputs#pumpState() reads entity 'pump_state'",
					"State ReducerErrorsTest.Valve.Closed of reducer com.github.sarxos.ha.deployment.ReducerErrorsTest$WrongStates#valveState() is not a record",
					"has more than one state with the name Open: ReducerErrorsTest.Valve.Automatic.Open, ReducerErrorsTest.Valve.Manual.Open")
				.accept(failure);
			ModelErrors
				.expectAll(UnknownEntityException.class,
					"Parameter missing of com.github.sarxos.ha.deployment.ReducerErrorsTest$Inputs#pumpState() reads entity 'nope', but the device has no such entity")
				.accept(failure);
			ModelErrors
				.expectAll(EntityTypeMismatchException.class,
					"Parameter level of com.github.sarxos.ha.deployment.ReducerErrorsTest$Inputs#pumpState() has type int, but entity 'level' has values of type Double")
				.accept(failure);
			ModelErrors
				.expectAll(InvalidWhenException.class,
					"ReducerErrorsTest$Outputs#limit is a @Numeric, but @When goes only on a @BinarySensor or a @Switch",
					"ReducerErrorsTest$Outputs#manual has @When(ReducerErrorsTest.PumpState.Running.class), but the framework cannot create",
					"ReducerErrorsTest$Outputs#stopped has @When(ReducerErrorsTest.PumpState.Off.class), the initial state of the reducer",
					"ReducerErrorsTest$Outputs#wrong has @When(String.class), but String is not a state of ReducerErrorsTest.PumpState",
					"ReducerErrorsTest$NoReducer#pumping has @When, but device no_reducer has no @Reducer method",
					"ReducerErrorsTest$Outputs#plain has @When, but it is not an entity")
				.accept(failure);
			ModelErrors
				.expect(DuplicateEntityException.class,
					"Device duplicate has 2 members that map to the same entity pump_state")
				.accept(failure);
		});

	@Test
	void test_failsBuild() {
		fail("The build must fail, so this method is never called.");
	}

	/**
	 * The states of a pump. {@code Running} has no constructor the framework can call.
	 */
	sealed interface PumpState {

		record Off() implements PumpState {}

		record On() implements PumpState {}

		record Running(String label) implements PumpState {}
	}

	@HaDevice(
		id = "two_reducers",
		name = "Two reducers")
	static class TwoReducers {

		@Reducer(
			name = "First",
			initial = PumpState.Off.class)
		PumpState first(final PumpState pump) {
			return pump;
		}

		@Reducer(
			name = "Second",
			initial = PumpState.Off.class)
		PumpState second(final PumpState pump) {
			return pump;
		}
	}

	@HaDevice(
		id = "private_reducer",
		name = "Private reducer")
	static class PrivateReducer {

		@Reducer(
			name = "Pump state",
			initial = PumpState.Off.class)
		private PumpState pumpState(final PumpState pump) {
			return pump;
		}
	}

	@HaDevice(
		id = "static_reducer",
		name = "Static reducer")
	static class StaticReducer {

		@Reducer(
			name = "Pump state",
			initial = PumpState.Off.class)
		static PumpState pumpState(final PumpState pump) {
			return pump;
		}
	}

	@HaDevice(
		id = "blank_name",
		name = "Blank name")
	static class BlankName {

		@Reducer(
			name = " ",
			initial = PumpState.Off.class)
		PumpState pumpState(final PumpState pump) {
			return pump;
		}
	}

	@HaDevice(
		id = "sampled_reducer",
		name = "Sampled reducer")
	static class SampledReducer {

		@Sampling(every = "5s")
		@Reducer(
			name = "Pump state",
			initial = PumpState.Off.class)
		PumpState pumpState(final PumpState pump) {
			return pump;
		}
	}

	@HaDevice(
		id = "computed_reducer",
		name = "Computed reducer")
	static class ComputedReducer {

		@Computing
		@Reducer(
			name = "Pump state",
			initial = PumpState.Off.class)
		PumpState pumpState(final PumpState pump) {
			return pump;
		}
	}

	@HaDevice(
		id = "not_sealed",
		name = "Not sealed")
	static class NotSealed {

		@Reducer(
			name = "Pump state",
			initial = PumpState.Off.class)
		String pumpState(final String pump) {
			return pump;
		}
	}

	@HaDevice(
		id = "no_current_state",
		name = "No current state")
	static class NoCurrentState {

		@Sensor(name = "Level")
		State<Double> level;

		@Reducer(
			name = "Pump state",
			initial = PumpState.Off.class)
		PumpState pumpState(@Entity("level") final double level) {
			return new PumpState.Off();
		}
	}

	@HaDevice(
		id = "wrong_initial",
		name = "Wrong initial")
	static class WrongInitial {

		@Reducer(
			name = "Pump state",
			initial = String.class)
		PumpState pumpState(final PumpState pump) {
			return pump;
		}
	}

	@HaDevice(
		id = "not_creatable",
		name = "Not creatable")
	static class NotCreatable {

		@Reducer(
			name = "Pump state",
			initial = PumpState.Running.class)
		PumpState pumpState(final PumpState pump) {
			return pump;
		}
	}

	@HaDevice(
		id = "inputs",
		name = "Inputs")
	static class Inputs {

		@Sensor(name = "Level")
		State<Double> level;

		@BinarySensor(name = "Pumping")
		@When(PumpState.On.class)
		State<Boolean> pumping;

		@Reducer(
			name = "Pump state",
			initial = PumpState.Off.class)
		PumpState pumpState(
				final PumpState pump,
				final int count,
				@Entity("nope") final Double missing,
				@Entity("pumping") final boolean own,
				@Entity("pump_state") final PumpState state,
				@Entity("level") final int level) {

			return pump;
		}
	}

	@HaDevice(
		id = "outputs",
		name = "Outputs")
	static class Outputs {

		@Numeric(name = "Limit")
		@When(PumpState.On.class)
		State<Double> limit;

		@Switch(name = "Manual")
		@When(PumpState.Running.class)
		State<Boolean> manual;

		@Switch(name = "Stopped")
		@When(PumpState.Off.class)
		State<Boolean> stopped;

		@BinarySensor(name = "Wrong")
		@When(String.class)
		State<Boolean> wrong;

		@When(PumpState.On.class)
		State<Boolean> plain;

		@Reducer(
			name = "Pump state",
			initial = PumpState.Off.class)
		PumpState pumpState(final PumpState pump) {
			return pump;
		}
	}

	@HaDevice(
		id = "no_reducer",
		name = "No reducer")
	static class NoReducer {

		@BinarySensor(name = "Pumping")
		@When(PumpState.On.class)
		State<Boolean> pumping;
	}

	@HaDevice(
		id = "duplicate",
		name = "Duplicate")
	static class Duplicate {

		@Sensor(name = "Pump state")
		State<String> pumpState;

		@Reducer(
			name = "Pump state",
			initial = PumpState.Off.class)
		PumpState pumpState(final PumpState pump) {
			return pump;
		}
	}

	/**
	 * The states of a valve. {@code Closed} is a class, and two states have the name {@code Open}.
	 */
	sealed interface Valve {

		final class Closed implements Valve {}

		sealed interface Manual extends Valve {

			record Open() implements Manual {}
		}

		sealed interface Automatic extends Valve {

			record Open() implements Automatic {}
		}
	}

	@HaDevice(
		id = "wrong_states",
		name = "Wrong states")
	static class WrongStates {

		@Reducer(
			name = "Valve state",
			initial = Valve.Closed.class)
		Valve valveState(final Valve valve) {
			return valve;
		}
	}
}
