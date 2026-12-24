package com.github.sarxos.ha.deployment;

import static java.time.Duration.ofMillis;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.logging.Level;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.Computing;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.runtime.ComputedSensorEvaluator;
import com.github.sarxos.ha.testkit.TestTimeService;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.inject.Inject;


/**
 * A computed sensor method runs under the registry lock. When it takes longer than
 * {@code ha.computed.slow-threshold}, the framework warns about it, each time. A fast method
 * gives no warning. The time comes from the {@link TestTimeService}, so the slow method only moves
 * the time and does not really wait.
 *
 * @author Bartosz Firyn (sarxos)
 */
class ComputedSensorSlowTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Scale.class))
		.overrideConfigKey("ha.computed.slow-threshold", "20ms")
		.setLogRecordPredicate(record -> ComputedSensorEvaluator.class
			.getName()
			.equals(record.getLoggerName()))
		.assertLogRecords(records -> {

			// The slow sensor is computed two times - at start and after the change of the
			// weight. The fast sensor is computed the same two times, but it is fast.

			assertThat(records)
				.filteredOn(record -> record
					.getMessage()
					.contains("Computed sensor scale.slow took 100 ms, more than 20 ms"))
				.hasSize(2)
				.allSatisfy(record -> assertThat(record.getLevel()).isEqualTo(Level.WARNING));

			assertThat(records)
				.filteredOn(record -> record
					.getMessage()
					.contains("Computed sensor scale.fast took"))
				.isEmpty();
		});

	/**
	 * A scale with a weight and two computed sensors. Both read the weight. The slow sensor moves
	 * the time 100 ms forward before it returns, which is more than the threshold of 20 ms in this
	 * test.
	 */
	@HaDevice(
		id = "scale",
		name = "Scale")
	static class Scale {

		/**
		 * The weight. Home Assistant can change it. Starts at 0.
		 */
		@Numeric(
			name = "Weight",
			max = 1000)
		State<Double> weight;

		/**
		 * The time of the tests. The slow sensor moves it forward.
		 */
		@Inject
		TestTimeService time;

		/**
		 * Returns the weight after 100 ms, like a method that reads slow hardware.
		 *
		 * @return The weight
		 */
		@Computing
		@Sensor(name = "Slow")
		double slow() {

			final var value = weight.get();

			time.advance(ofMillis(100));

			return value;
		}

		/**
		 * Returns the weight at once.
		 *
		 * @return The weight
		 */
		@Computing
		@Sensor(name = "Fast")
		double fast() {
			return weight.get();
		}
	}

	@Inject
	Scale scale;

	@Test
	void test_warnsForEachSlowComputation() {

		// The change of the weight computes both sensors again.

		scale.weight.set(5.0);
	}
}
