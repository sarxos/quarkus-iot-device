package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.deployment.errors.InvalidEntityMethodException;

import io.quarkus.test.QuarkusExtensionTest;


/**
 * An entity method that the framework cannot call fails the build - a method with an entity
 * annotation other than {@link Sensor}, a sensor method with parameters and a private sensor
 * method.
 */
class InvalidEntityMethodTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Probe.class))
		.assertException(ModelErrors.expectAll(
			InvalidEntityMethodException.class,
			"Probe#relay() is a method with @Switch, but only @Sensor can be a method",
			"Probe#reading() has parameters",
			"Probe#hidden() is private"));

	@Test
	void test_failsBuild() {
		fail("The build must fail, so this method is never called.");
	}

	@HaDevice(name = "Probe")
	static class Probe {

		@Switch(name = "Relay")
		boolean relay() {
			return false;
		}

		@Sensor(
			name = "Reading",
			every = "1s")
		long reading(final int channel) {
			return channel;
		}

		@Sensor(
			name = "Hidden",
			every = "1s")
		private long hidden() {
			return 0;
		}
	}
}
