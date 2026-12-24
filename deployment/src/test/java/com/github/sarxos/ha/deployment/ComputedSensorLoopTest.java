package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.logging.Level;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.Computing;
import com.github.sarxos.ha.api.Entity;
import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.runtime.DeviceRegistry;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * An observer of a computed sensor can change an entity that the sensor reads. This is a loop. The
 * registry stops it after {@code ha.computed.max-rounds} rounds of computation and logs an error.
 * The code that changed the entity gets no exception, and the registry continues to work.
 *
 * @author Bartosz Firyn (sarxos)
 */
class ComputedSensorLoopTest {

	private static final EntityAddress NEXT = new EntityAddress("counter", "next");

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Counter.class, Echo.class))
		.overrideConfigKey("ha.computed.max-rounds", "5")
		.setLogRecordPredicate(record -> DeviceRegistry.class
			.getName()
			.equals(record.getLoggerName()))
		.assertLogRecords(records -> assertThat(records).anySatisfy(record -> {
			assertThat(record.getLevel()).isEqualTo(Level.SEVERE);
			assertThat(record.getMessage())
				.contains("Computed sensors counter.next still change after 5 rounds");
		}));

	/**
	 * A counter. The next value is the input plus 1.
	 */
	@HaDevice(
		id = "counter",
		name = "Counter")
	static class Counter {

		/**
		 * The input. Home Assistant can change it. Starts at 0.
		 */
		@Numeric(
			name = "Input",
			max = 1000)
		State<Double> input;

		/**
		 * How many times the framework called {@link #next()}. Not an entity, only a counter for
		 * the tests.
		 */
		int nextCalls;

		/**
		 * Computes the next value.
		 *
		 * @return The input plus 1
		 */
		@Computing
		@Sensor(name = "Next")
		double next() {

			nextCalls++;

			return input.get() + 1;
		}
	}

	/**
	 * Sets the input to the next value, when enabled. Then the next value changes again, and so
	 * on. This makes a loop. It is disabled at start, so the application can start.
	 */
	@Singleton
	static class Echo {

		@Inject
		Counter counter;

		/**
		 * When true, each change of the next value sets the input.
		 */
		boolean enabled;

		void onNext(@Observes @Entity("next") final Changed<Double> change) {
			if (enabled) {
				counter.input.set(change.newValue());
			}
		}
	}

	@Inject
	DeviceRegistry registry;

	@Inject
	Counter counter;

	@Inject
	Echo echo;

	@Test
	void test_stopsLoopAfterMaxRounds() {

		final var calls = counter.nextCalls;

		// Each round computes the next value, and the echo sets it as the input. The registry
		// stops after 5 rounds. The change of the input gives no exception.

		echo.enabled = true;
		counter.input.set(5.0);

		assertThat(counter.nextCalls).isEqualTo(calls + 5);

		// Without the echo there is no loop. The registry continues to work.

		echo.enabled = false;
		counter.input.set(20.0);

		assertThat(counter.nextCalls).isEqualTo(calls + 6);
		assertThat(value(NEXT)).isEqualTo(21.0);
	}

	private Object value(final EntityAddress address) {
		return registry
			.findEntity(address)
			.orElseThrow()
			.get();
	}
}
