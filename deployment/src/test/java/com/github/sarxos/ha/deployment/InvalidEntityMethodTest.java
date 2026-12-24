package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.Computing;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.deployment.errors.InvalidEntityMethodException;

import io.quarkus.test.QuarkusExtensionTest;


/**
 * An entity method that the framework cannot call fails the build - a method with an entity
 * annotation other than {@link Sensor} and {@code @BinarySensor}, also with a policy, a sensor
 * method with parameters and a private sensor method.
 */
class InvalidEntityMethodTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Probe.class))
		.assertException(ModelErrors.expectAll(
			InvalidEntityMethodException.class,
			"Probe#relay() is a method with @Switch, but only @Sensor and @BinarySensor can be a method",
			"Probe#level() is a method with @Numeric, but only @Sensor and @BinarySensor can be a method",
			"Probe#reading() has parameters",
			"Probe#hidden() is private"));

	@Test
	void test_failsBuild() {
		fail("The build must fail, so this method is never called.");
	}

	@HaDevice(name = "Probe")
	static class Probe {

		@Switch(name = "Relay")
		@Sampling(every = "1s")
		boolean relay() {
			return false;
		}

		@Numeric(
			name = "Level",
			min = 0,
			max = 10)
		@Computing
		double level() {
			return 0;
		}

		@Sampling(every = "1s")
		@Sensor(name = "Reading")
		long reading(final int channel) {
			return channel;
		}

		@Sampling(every = "1s")
		@Sensor(name = "Hidden")
		private long hidden() {
			return 0;
		}
	}
}
