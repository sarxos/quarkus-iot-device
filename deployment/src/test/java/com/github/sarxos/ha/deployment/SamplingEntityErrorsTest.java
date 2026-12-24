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
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.Source;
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
			"Valve#noSample has @Sampling(every = \"5s\"), but its initial value is not Source.of(...)",
			"Valve#noSampling has Source.of(...) as its initial value, but no @Sampling",
			"Valve#zero has @Sampling(every = \"0s\"), which is not a positive period",
			"Valve#supply has @Sampling or Source.of(...), but it is a @Switch",
			"Valve#sampledSwitch has @Sampling or Source.of(...), but it is a @Switch",
			"Valve#sampledNumber has @Sampling or Source.of(...), but it is a @Numeric",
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

		@Sampling(every = "5s")
		@Sensor(name = "No sample")
		State<Double> noSample;

		@BinarySensor(name = "No sampling")
		State<Boolean> noSampling = Source.of(Probe::isWet);

		@Sampling(every = "0s")
		@BinarySensor(name = "Zero")
		State<Boolean> zero = Source.of(Probe::isWet);

		@Switch(name = "Supply")
		@Sampling(every = "1s")
		State<Boolean> supply = Source.of(Probe::isWet);

		@Switch(name = "Sampled switch")
		@Sampling(every = "1s")
		State<Boolean> sampledSwitch;

		@Numeric(
			name = "Sampled number",
			min = 0,
			max = 10)
		@Sampling(every = "1s")
		State<Double> sampledNumber;

		@Sampling(every = "1s")
		@BinarySensor(name = "Missing")
		State<Boolean> missing = Source.of(Missing::isOpen);

		@Sampling(every = "1s")
		@BinarySensor(name = "Untyped")
		State<Boolean> untyped = Source.of(source -> true);

		@Sampling(every = "1s")
		@BinarySensor(name = "Indirect")
		State<Boolean> indirect = Source.of(IS_WET);

		@Sampling(every = "1s")
		@BinarySensor(name = "Ambiguous")
		State<Boolean> ambiguous = Source.of(Gate::isOpen);

		@Sampling(every = "1s")
		@BinarySensor(name = "Qualified")
		State<Boolean> qualified = Source.of(Tap::isOpen);

		@Sampling(every = "1s")
		@Sensor(name = "Scoped")
		State<Double> scoped = Source.of(Meter::read);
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
