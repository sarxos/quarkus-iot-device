package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.Entity;
import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Reducer;
import com.github.sarxos.ha.api.Reducer.When;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.runtime.DeviceRegistry;
import com.github.sarxos.ha.runtime.ReducerEvaluator;
import com.github.sarxos.ha.runtime.Ticker;
import com.github.sarxos.ha.testkit.TestTimeService;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.inject.Inject;


/**
 * A reducer that takes the time. It gets the time of the step from the time service, and runs on
 * each tick, so time alone can change its state. A reducer without time does not run on a tick.
 *
 * @author Bartosz Firyn (sarxos)
 */
class ReducerTimeTest {

	private static final EntityAddress MOTION = new EntityAddress("porch", "motion");
	private static final EntityAddress LIT = new EntityAddress("porch", "lit");
	private static final EntityAddress COUNTER_MOTION = new EntityAddress("counter", "motion");

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(
			Light.class,
			Light.Off.class,
			Light.On.class,
			Porch.class,
			Counter.class))
		.overrideConfigKey("ha.tick.enabled", "false");

	@Inject
	DeviceRegistry registry;

	@Inject
	ReducerEvaluator reducers;

	@Inject
	TestTimeService time;

	@Inject
	Ticker ticker;

	@BeforeEach
	void reset() {
		set(MOTION, false);
		time.advance(Duration.ofMinutes(10));
		ticker.fire();
	}

	@Test
	void test_getsTimeOfStep() {

		final var start = time.now();

		set(MOTION, true);

		assertThat(reducers.stateOf("porch")).contains(new Light.On(start));
		assertThat(value(LIT)).isEqualTo(true);
	}

	@Test
	void test_timeAloneChangesState() {

		set(MOTION, true);
		set(MOTION, false);

		time.advance(Duration.ofSeconds(4));
		ticker.fire();

		assertThat(value(LIT)).isEqualTo(true);

		time.advance(Duration.ofSeconds(1));
		ticker.fire();

		assertThat(reducers.stateOf("porch")).contains(new Light.Off());
		assertThat(value(LIT)).isEqualTo(false);
	}

	@Test
	void test_reducerWithoutTimeDoesNotRunOnTick() {

		final var before = Counter.steps;

		ticker.fire();
		ticker.fire();

		assertThat(Counter.steps).isEqualTo(before);

		final var motion = (Boolean) value(COUNTER_MOTION);

		set(COUNTER_MOTION, !motion);

		assertThat(Counter.steps).isEqualTo(before + 1);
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
	 * The state of a porch light, which stays on five seconds after the last motion.
	 */
	sealed interface Light {

		/**
		 * The light is off.
		 */
		record Off() implements Light {}

		/**
		 * The light is on.
		 *
		 * @param since the time of the last motion
		 */
		record On(Instant since) implements Light {}

		/**
		 * Lights on motion, and goes off five seconds after the last motion.
		 *
		 * @param motion whether something moves now
		 * @param now the time of the step
		 * @return The next state
		 */
		default Light next(final boolean motion, final Instant now) {

			if (motion) {
				return new On(now);
			}

			return switch (this) {
				case On on when now.isBefore(on.since().plusSeconds(5)) -> on;
				case On _ -> new Off();
				case Off off -> off;
			};
		}
	}

	/**
	 * A porch with a motion sensor and a light.
	 */
	@HaDevice(
		id = "porch",
		name = "Porch")
	static class Porch {

		@BinarySensor(name = "Motion")
		State<Boolean> motion;

		@BinarySensor(name = "Lit")
		@When(Light.On.class)
		State<Boolean> lit;

		@Reducer(
			name = "Light state",
			initial = Light.Off.class)
		Light lightState(
				final Light light,
				@Entity("motion") final boolean motion,
				final Instant now) {

			return light.next(motion, now);
		}
	}

	/**
	 * A device whose reducer has no time. It counts its steps.
	 */
	@HaDevice(
		id = "counter",
		name = "Counter")
	static class Counter {

		static volatile int steps;

		@BinarySensor(name = "Motion")
		State<Boolean> motion;

		@Reducer(
			name = "Light state",
			initial = Light.Off.class)
		Light lightState(
				final Light light,
				@Entity("motion") final boolean motion) {

			steps++;

			return light;
		}
	}
}
