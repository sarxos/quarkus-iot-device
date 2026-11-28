package com.github.sarxos.ha.deployment;

import static org.junit.jupiter.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.deployment.errors.DeviceMissingException;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.inject.Singleton;


/**
 * An entity field in a class without {@link HaDevice} fails the build.
 */
class DeviceMissingTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Thermometer.class))
		.assertException(ModelErrors.expect(
			DeviceMissingException.class,
			"Thermometer#temperature",
			"which is not a device. Annotate Thermometer with @HaDevice"));

	@Test
	void test_failsBuild() {
		fail("The build must fail, so this method is never called.");
	}

	@Singleton
	static class Thermometer {

		@Sensor(name = "Temperature")
		State<Double> temperature;
	}
}
