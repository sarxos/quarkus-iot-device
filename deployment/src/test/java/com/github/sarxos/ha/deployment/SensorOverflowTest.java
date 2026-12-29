package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.LogRecord;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.Computing;
import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.StateUnavailableException;
import com.github.sarxos.ha.runtime.ComputedSensorEvaluator;
import com.github.sarxos.ha.runtime.DeviceRegistry;
import com.github.sarxos.ha.runtime.EntityState;
import com.github.sarxos.ha.runtime.SensorSampler;
import com.github.sarxos.ha.runtime.Ticker;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;


/**
 * A sensor method that calls itself through another bean does not overflow the stack any more. The
 * call of the sensor method returns the previous value of the sensor. The sensors here have no
 * previous value, so the call throws {@link StateUnavailableException}. The framework handles it
 * like any exception - the sensor keeps no value, a warning goes to the log, and the other sensors
 * work.
 */
class SensorOverflowTest {

	private static final EntityAddress VALUE = new EntityAddress("spiral", "value");

	private static final EntityAddress SAMPLE = new EntityAddress("spiral", "sample");

	private static final EntityAddress STEADY = new EntityAddress("spiral", "steady");

	/**
	 * Loggers of the warnings this test expects.
	 */
	// The log record comes from the class loader of the application, so the test compares names
	// of classes, not classes.

	private static final String UNAVAILABLE = StateUnavailableException.class.getName();

	private static final Set<String> LOGGERS = Set.of(
		ComputedSensorEvaluator.class.getName(),
		SensorSampler.class.getName());

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Spiral.class, Relay.class))
		.overrideConfigKey("quarkus.iot-device.tick.enabled", "false")
		.setLogRecordPredicate(record -> LOGGERS.contains(record.getLoggerName()))
		.assertLogRecords(SensorOverflowTest::assertWarnings);

	/**
	 * A device whose sensor methods call themselves through the relay bean. The calls in the
	 * relay are outside the device class, so the build does not see the cycles.
	 */
	@HaDevice(
		id = "spiral",
		name = "Spiral")
	static class Spiral {

		@Inject
		Relay relay;

		/**
		 * A computed sensor that calls itself through the relay.
		 *
		 * @return Never returns, the stack overflows
		 */
		@Computing
		@Sensor(name = "Value")
		double value() {
			return relay.value(this);
		}

		/**
		 * A sampling sensor that calls itself through the relay.
		 *
		 * @return Never returns, the stack overflows
		 */
		@Sampling(every = "1s")
		@Sensor(name = "Sample")
		double sample() {
			return relay.sample(this);
		}

		/**
		 * A correct sampling sensor of the same device.
		 *
		 * @return Always 7
		 */
		@Sampling(every = "1s")
		@Sensor(name = "Steady")
		double steady() {
			return 7;
		}
	}

	/**
	 * Calls the sensor methods of the spiral back.
	 */
	@ApplicationScoped
	static class Relay {

		/**
		 * Calls the computed sensor of the spiral.
		 *
		 * @param spiral the device
		 * @return Never returns, the stack overflows
		 */
		double value(final Spiral spiral) {
			return spiral.value();
		}

		/**
		 * Calls the sampling sensor of the spiral.
		 *
		 * @param spiral the device
		 * @return Never returns, the stack overflows
		 */
		double sample(final Spiral spiral) {
			return spiral.sample();
		}
	}

	@Inject
	DeviceRegistry registry;

	@Inject
	Ticker ticker;

	@Test
	void test_handlesStackOverflowLikeException() {

		// The computation at start read its own value, which is not known yet, so the computed
		// sensor has no value.

		assertThat(entity(VALUE).get()).isNull();

		// The tick calls both sampling methods. The failure of one does not stop the other.

		ticker.fire();

		assertThat(entity(SAMPLE).get()).isNull();
		assertThat(entity(STEADY).get()).isEqualTo(7.0);
	}

	/**
	 * Expects a warning for the computed sensor with the overflow wrapped in an exception, and a
	 * warning for the sampling sensor with the overflow itself.
	 *
	 * @param records the log records of the evaluator and the sampler
	 */
	private static void assertWarnings(final List<LogRecord> records) {

		assertThat(records).allSatisfy(record -> {
			assertThat(record.getLevel()).isEqualTo(Level.WARNING);
		});
		assertThat(records).anySatisfy(record -> {
			assertThat(record.getLoggerName()).isEqualTo(ComputedSensorEvaluator.class.getName());
			assertThat(record.getThrown()).hasMessageContaining("spiral.value");
			assertThat(record.getThrown().getClass().getName()).isEqualTo(UNAVAILABLE);
		});
		assertThat(records).anySatisfy(record -> {
			assertThat(record.getLoggerName()).isEqualTo(SensorSampler.class.getName());
			assertThat(record.getThrown()).hasMessageContaining("spiral.sample");
			assertThat(record.getThrown().getClass().getName()).isEqualTo(UNAVAILABLE);
		});
	}

	/**
	 * Finds the state of an entity.
	 *
	 * @param address the address of the entity
	 * @return State of the entity
	 */
	private EntityState<?> entity(final EntityAddress address) {
		return registry
			.findEntity(address)
			.orElseThrow();
	}
}
