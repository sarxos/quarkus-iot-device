package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.logging.Level;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.Computing;
import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.runtime.ComputedSensorEvaluator;
import com.github.sarxos.ha.runtime.DeviceRegistry;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.inject.Inject;


/**
 * A computed sensor method can fail. The sensor then keeps its last value, and a warning goes to
 * the log. The entities the method read before the failure become dependencies, together with the
 * old ones. Thus a change of the entity that caused the failure computes the sensor again, and the
 * sensor gets a correct value again.
 *
 * @author Bartosz Firyn (sarxos)
 */
class ComputedSensorFailureTest {

	private static final EntityAddress FLOW = new EntityAddress("meter", "flow");

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Meter.class))
		.setLogRecordPredicate(record -> ComputedSensorEvaluator.class
			.getName()
			.equals(record.getLoggerName()))
		.assertLogRecords(records -> assertThat(records).allSatisfy(record -> {
			assertThat(record.getLevel()).isEqualTo(Level.WARNING);
			assertThat(record.getThrown()).isInstanceOf(ArithmeticException.class);
		}));

	/**
	 * A water meter. It measures a volume of water in a time, and computes the flow from them.
	 * The time starts at 0, so the first computation of the flow fails.
	 */
	@HaDevice(
		id = "meter",
		name = "Meter")
	static class Meter {

		/**
		 * The volume of water. Home Assistant can change it. Starts at 100.
		 */
		@Numeric(
			name = "Volume",
			max = 1000,
			initial = 100)
		State<Double> volume;

		/**
		 * The time in which the volume flowed. Home Assistant can change it. Starts at 0.
		 */
		@Numeric(
			name = "Time",
			unit = "min",
			initial = 0)
		State<Double> minutes;

		/**
		 * How many times the framework called {@link #flow()}. Not an entity, only a counter for
		 * the tests.
		 */
		int flowCalls;

		/**
		 * Computes the flow. The method reads the minutes first. When the time is 0, the method
		 * fails before it reads the volume.
		 *
		 * @return The flow in liters per minute
		 */
		@Computing
		@Sensor(
			name = "Flow",
			unit = "L/min")
		double flow() {

			flowCalls++;

			final var time = minutes.get();

			if (time == 0) {
				throw new ArithmeticException("The time is 0, the flow is unknown");
			}

			return volume.get() / time;
		}
	}

	@Inject
	DeviceRegistry registry;

	@Inject
	Meter meter;

	@Test
	void test_recoversAfterFailure() {

		// The first computation failed, so the flow has no value. Before the failure the method
		// read the minutes, so the minutes are a dependency.

		assertThat(value(FLOW)).isNull();

		meter.minutes.set(5.0);

		assertThat(value(FLOW)).isEqualTo(20.0);

		// The method fails again. The flow keeps the last value.

		meter.minutes.set(0.0);

		assertThat(value(FLOW)).isEqualTo(20.0);

		// The failed computation did not read the volume, but the volume stays a dependency from
		// the computation before. A change of the volume computes the flow again.

		final var calls = meter.flowCalls;

		meter.volume.set(200.0);

		assertThat(meter.flowCalls).isEqualTo(calls + 1);
		assertThat(value(FLOW)).isEqualTo(20.0);

		// Correct minutes give a correct flow again.

		meter.minutes.set(4.0);

		assertThat(value(FLOW)).isEqualTo(50.0);
	}

	private Object value(final EntityAddress address) {
		return registry
			.findEntity(address)
			.orElseThrow()
			.get();
	}
}
