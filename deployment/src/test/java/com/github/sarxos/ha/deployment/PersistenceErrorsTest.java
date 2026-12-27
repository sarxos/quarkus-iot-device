package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Persistent;
import com.github.sarxos.ha.api.Reducer;
import com.github.sarxos.ha.api.Reducer.When;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.Source;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.api.Transient;
import com.github.sarxos.ha.deployment.errors.InvalidPersistenceException;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.inject.Singleton;


/**
 * A wrong declaration of what survives a restart fails the build - both annotations together,
 * an annotation on a sampling entity, on a sensor field, on an entity with {@code @When}, on a
 * field that is not an entity or on a type that is not a state of a reducer, and the Java keyword
 * {@code transient} on an entity field. The valid declarations in the same device give no error.
 */
class PersistenceErrorsTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(
			Boiler.class,
			Mode.class,
			Mode.Off.class,
			Mode.On.class,
			Mode.Boost.class,
			Thermometer.class,
			ThermometerSim.class))
		.assertException(ModelErrors
			.expectAll(
				InvalidPersistenceException.class,
				"Boiler#both has both @Transient and @Persistent",
				"Boiler#sampled has @Transient, but it is a sampling entity",
				"Boiler#measured has @Persistent, but it is a @Sensor, which a human does not set",
				"Boiler#alarm has @Transient, but it is a @BinarySensor, which a human does not set",
				"Boiler#running has @Persistent, but it also has @When",
				"Boiler#plain has @Transient, but it is not an entity",
				"Boiler#keyword has the Java keyword transient",
				"add @Transient when the entity must start from its initial value",
				"State PersistenceErrorsTest.Mode.Boost has both @Transient and @Persistent",
				"Type PersistenceErrorsTest.Mode has @Persistent, but it is not a state of a reducer",
				"Type PersistenceErrorsTest.ThermometerSim has @Transient, but it is not a state of a reducer")
			.andThen(ModelErrors.expectNone(InvalidPersistenceException.class, "Mode.On"))
			.andThen(ModelErrors.expectNone(InvalidPersistenceException.class, "Boiler#relay"))
			.andThen(ModelErrors.expectNone(InvalidPersistenceException.class, "Boiler#limit"))
			.andThen(ModelErrors.expectNone(InvalidPersistenceException.class, "Boiler#ecoMode")));

	@Test
	void test_failsBuild() {
		fail("The build must fail, so this method is never called.");
	}

	/**
	 * A boiler with one wrong declaration per field, and three valid ones: a {@code @Transient}
	 * relay, a {@code @Persistent} number and a switch without an annotation.
	 */
	@HaDevice(name = "Boiler")
	static class Boiler {

		/**
		 * Valid - a switch that drives hardware starts OFF after a restart.
		 */
		@Transient
		@Switch(name = "Relay")
		State<Boolean> relay;

		/**
		 * Valid - a number says explicitly what is the default.
		 */
		@Persistent
		@Numeric(name = "Limit")
		State<Double> limit;

		/**
		 * Valid - a switch without an annotation is persistent.
		 */
		@Switch(name = "Eco mode")
		State<Boolean> ecoMode;

		/**
		 * Wrong - the two annotations say the opposite.
		 */
		@Transient
		@Persistent
		@Switch(name = "Both")
		State<Boolean> both;

		/**
		 * Wrong - the framework reads the thermometer again after a restart.
		 */
		@Transient
		@Sampling(every = "1s")
		@Sensor(name = "Sampled")
		State<Double> sampled = Source.of(Thermometer::read);

		/**
		 * Wrong - the device sets the sensor, not a human.
		 */
		@Persistent
		@Sensor(name = "Measured")
		State<Double> measured;

		/**
		 * Wrong - the device sets the binary sensor, not a human.
		 */
		@Transient
		@BinarySensor(name = "Alarm")
		State<Boolean> alarm;

		/**
		 * Wrong - the state of the reducer decides about the restart.
		 */
		@Persistent
		@Switch(name = "Running")
		@When(Mode.On.class)
		State<Boolean> running;

		/**
		 * Wrong - not an entity, so the annotation would do nothing.
		 */
		@Transient
		Integer plain;

		/**
		 * Wrong - the Java keyword instead of the annotation.
		 */
		@Switch(name = "Keyword")
		transient State<Boolean> keyword;

		/**
		 * Keeps the mode as it is.
		 *
		 * @param mode the current mode
		 * @return The same mode
		 */
		@Reducer(
			name = "Mode",
			initial = Mode.Off.class)
		Mode mode(final Mode mode) {
			return mode;
		}
	}

	/**
	 * State of the reducer of the boiler. Wrong - the annotation goes on the states.
	 */
	@Persistent
	sealed interface Mode {

		/**
		 * The boiler does not heat.
		 */
		record Off() implements Mode {}

		/**
		 * The boiler heats. Valid - it does not heat after a restart.
		 */
		@Transient
		record On() implements Mode {}

		/**
		 * Quantum superposition is forbidden! Either transient or persistent, not both.
		 * Although one could write {@code |state> = (|@Persistent> + |@Transient>) / sqrt(2)}, we
		 * believe in imperative logic.
		 * <p>
		 * The boiler heats with full power! The power of thermodynamic! Ha ha ha XD
		 */
		@Transient
		@Persistent
		record Boost() implements Mode {}
	}

	/**
	 * Source of the sampling entity.
	 */
	interface Thermometer {

		/**
		 * Reads the temperature.
		 *
		 * @return The temperature
		 */
		double read();
	}

	/**
	 * Simulated thermometer, so the sampling entity has a bean to read. Wrong - it is a bean, not a
	 * state of a reducer.
	 */
	@Transient
	@Singleton
	static class ThermometerSim implements Thermometer {

		/**
		 * Reads a fixed temperature.
		 *
		 * @return Always 20 degrees
		 */
		@Override
		public double read() {
			return 20;
		}
	}
}
