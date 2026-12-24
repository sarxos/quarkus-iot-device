package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

import org.apache.commons.lang3.exception.ExceptionUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.Computing;
import com.github.sarxos.ha.api.Entity;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * A loop of computed sensors at start is an error in the device model, so it fails the start.
 *
 * @author Bartosz Firyn (sarxos)
 */
class ComputedSensorStartLoopTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Counter.class, Echo.class))
		.overrideConfigKey("ha.computed.max-rounds", "5")
		.assertException(ComputedSensorStartLoopTest::assertLoopError);

	@Test
	void test_failsStart() {
		fail("The start must fail, so this method is never called.");
	}

	/**
	 * Expects an {@link IllegalStateException} about the loop somewhere in the causes of the
	 * failure.
	 *
	 * @param failure the start failure
	 */
	private static void assertLoopError(final Throwable failure) {

		final var causes = ExceptionUtils.getThrowableList(failure);

		assertThat(causes).anySatisfy(cause -> {
			assertThat(cause).isInstanceOf(IllegalStateException.class);
			assertThat(cause.getMessage()).contains("Computed sensors counter.next still change after 5 rounds");
		});
	}

	/**
	 * A counter. The next value is the input plus 1.
	 */
	@HaDevice(
		id = "counter",
		name = "Counter")
	static class Counter {

		/**
		 * The input. Starts at 0.
		 */
		@Numeric(
			name = "Input",
			max = 1000)
		State<Double> input;

		/**
		 * Computes the next value.
		 *
		 * @return The input plus 1
		 */
		@Computing
		@Sensor(name = "Next")
		double next() {
			return input.get() + 1;
		}
	}

	/**
	 * Sets the input to each next value. The first computation at start already starts the loop.
	 */
	@Singleton
	static class Echo {

		@Inject
		Counter counter;

		void onNext(@Observes @Entity("next") final Changed<Double> change) {
			counter.input.set(change.newValue());
		}
	}
}
