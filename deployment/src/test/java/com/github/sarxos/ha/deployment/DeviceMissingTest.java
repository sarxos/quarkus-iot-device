package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.deployment.errors.DeviceMissingException;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.inject.Singleton;


/**
 * An entity field or entity method in a class without {@link HaDevice} fails the build. An entity
 * method of an interface that no device implements is a mixin nobody uses, which is fine.
 */
class DeviceMissingTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Thermometer.class, Unused.class))
		.assertException(ModelErrors.expectAll(
			DeviceMissingException.class,
			"Thermometer#temperature",
			"Thermometer#battery()",
			"which is not a device. Annotate Thermometer with @HaDevice"));

	@Test
	void test_failsBuild() {
		fail("The build must fail, so this method is never called.");
	}

	@Singleton
	static class Thermometer {

		@Sensor(name = "Temperature")
		State<Double> temperature;

		@Sampling(every = "60s")
		@Sensor(name = "Battery")
		int battery() {
			return 100;
		}
	}

	interface Unused {

		@Sampling(every = "60s")
		@Sensor(name = "Unused")
		default int unused() {
			return 0;
		}
	}
}
