package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.Computing;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * A computed sensor that calls the method of another computed sensor reads its entity. Both read
 * the same input, so one change of the input makes both dirty. The outer sensor must not publish
 * a value made of the new input and the old value of the inner sensor (a glitch).
 */
class ComputedSensorChainTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Chain.class, Totals.class))
		.overrideConfigKey("quarkus.iot-device.tick.enabled", "false");

	/**
	 * The outer sensor reads the level and the inner sensor. A change of the factor computes only
	 * the inner sensor, and its value stays the same. After that the inner sensor is the last
	 * reader of the level, so a round in the order of the readers computes the outer sensor first.
	 */
	@HaDevice(
		id = "chain",
		name = "Chain")
	static class Chain {

		@Numeric(
			name = "Level",
			max = 100,
			initial = 10)
		State<Double> level;

		@Numeric(
			name = "Factor",
			max = 100,
			initial = 1)
		State<Double> factor;

		@Computing
		@Sensor(name = "Total")
		double total() {

			final var current = level.get();

			return doubled() + current;
		}

		@Computing
		@Sensor(name = "Doubled")
		double doubled() {

			final var isPositive = factor.get() > 0;

			return isPositive ? level.get() * 2 : 0;
		}
	}

	/**
	 * Records the values of the total.
	 */
	@Singleton
	public static class Totals {

		final List<Object> values = new CopyOnWriteArrayList<>();

		void onChanged(@Observes final Changed<?> change) {

			final var isTotal = "total".equals(change.entity());

			if (isTotal) {
				values.add(change.newValue());
			}
		}
	}

	@Inject
	Chain chain;

	@Inject
	Totals totals;

	@Test
	void test_outerSensorSeesNewInnerValue() {

		assertThat(chain.total()).isEqualTo(30.0);

		chain.factor.set(2.0);
		totals.values.clear();
		chain.level.set(20.0);

		assertThat(chain.total()).isEqualTo(60.0);
		assertThat(totals.values).containsExactly(60.0);
	}
}
