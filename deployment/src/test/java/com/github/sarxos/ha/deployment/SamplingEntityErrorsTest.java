package com.github.sarxos.ha.deployment;

import static java.lang.annotation.ElementType.FIELD;
import static java.lang.annotation.ElementType.TYPE;
import static java.lang.annotation.RetentionPolicy.RUNTIME;
import static org.assertj.core.api.Assertions.fail;

import java.lang.annotation.Retention;
import java.lang.annotation.Target;
import java.util.function.Function;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sample;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.deployment.errors.SamplingEntityException;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Qualifier;
import jakarta.inject.Singleton;


/**
 * Wrong sampling entities stop the build, each with its own message.
 *
 * @author Bartosz Firyn (sarxos)
 */
class SamplingEntityErrorsTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(
			Valve.class,
			Probe.class,
			ProbeSim.class,
			Missing.class,
			Gate.class,
			FirstGate.class,
			SecondGate.class,
			Tap.class,
			KitchenTap.class,
			Kitchen.class,
			Meter.class,
			RequestMeter.class))
		.assertException(ModelErrors.expectAll(
			SamplingEntityException.class,
			"Valve#noSample has every = \"5s\", but its initial value is not Sample.of(...)",
			"Valve#noPeriod has every = \"\", which is not a positive period",
			"Valve#supply is a @Switch, which takes commands from Home Assistant",
			"Valve#missing reads values from",
			"Valve#untyped does not tell which bean gives the values",
			"Valve#indirect does not tell which bean gives the values",
			"Valve#ambiguous reads values from",
			"more than one bean has this type: SamplingEntityErrorsTest$FirstGate, SamplingEntityErrorsTest$SecondGate",
			"Valve#qualified reads values from",
			"but every bean of this type has a qualifier",
			"Valve#scoped reads values from",
			"but its bean SamplingEntityErrorsTest$RequestMeter is @RequestScoped"));

	@Test
	void test_failsBuild() {
		fail("The build must fail, so this method is never called.");
	}

	@HaDevice(name = "Valve")
	static class Valve {

		@Sensor(
			name = "No sample",
			every = "5s")
		State<Double> noSample;

		@BinarySensor(name = "No period")
		State<Boolean> noPeriod = Sample.of(Probe::isWet);

		@Switch(name = "Supply")
		State<Boolean> supply = Sample.of(Probe::isWet);

		@BinarySensor(
			name = "Missing",
			every = "1s")
		State<Boolean> missing = Sample.of(Missing::isOpen);

		@BinarySensor(
			name = "Untyped",
			every = "1s")
		State<Boolean> untyped = Sample.of(source -> true);

		@BinarySensor(
			name = "Indirect",
			every = "1s")
		State<Boolean> indirect = Sample.of(IS_WET);

		@BinarySensor(
			name = "Ambiguous",
			every = "1s")
		State<Boolean> ambiguous = Sample.of(Gate::isOpen);

		@BinarySensor(
			name = "Qualified",
			every = "1s")
		State<Boolean> qualified = Sample.of(Tap::isOpen);

		@Sensor(
			name = "Scoped",
			every = "1s")
		State<Double> scoped = Sample.of(Meter::read);
	}

	/**
	 * A sampler kept in a constant. The bytecode of Valve reads the constant, so it does not tell
	 * the source type.
	 */
	static final Function<Probe, Boolean> IS_WET = Probe::isWet;

	interface Probe {

		boolean isWet();
	}

	@Singleton
	static class ProbeSim implements Probe {

		@Override
		public boolean isWet() {
			return false;
		}
	}

	interface Missing {

		boolean isOpen();
	}

	interface Gate {

		boolean isOpen();
	}

	@Singleton
	static class FirstGate implements Gate {

		@Override
		public boolean isOpen() {
			return false;
		}
	}

	@Singleton
	static class SecondGate implements Gate {

		@Override
		public boolean isOpen() {
			return true;
		}
	}

	interface Tap {

		boolean isOpen();
	}

	@Qualifier
	@Retention(RUNTIME)
	@Target({ TYPE, FIELD })
	@interface Kitchen {}

	@Kitchen
	@Singleton
	static class KitchenTap implements Tap {

		@Override
		public boolean isOpen() {
			return false;
		}
	}

	interface Meter {

		Double read();
	}

	@RequestScoped
	static class RequestMeter implements Meter {

		@Override
		public Double read() {
			return 1.0;
		}
	}
}
