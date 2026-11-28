package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.api.SensorDeviceClass.VOLUME;
import static org.junit.jupiter.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.deployment.errors.IncompatibleUnitException;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.inject.Singleton;


/**
 * A volume measured in centimetres would be refused by Home Assistant, so it fails the build.
 */
class IncompatibleUnitTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Barrel.class))
		.assertException(ModelErrors.expect(
			IncompatibleUnitException.class,
			"Barrel#volume",
			"device class VOLUME, which Home Assistant does not accept with unit 'cm'",
			"L, mL, gal"));

	@Test
	void test_failsBuild() {
		fail("The build must fail, so this method is never called.");
	}

	@Singleton
	@HaDevice(name = "Barrel")
	static class Barrel {

		@Sensor(
			name = "Volume",
			unit = "cm",
			deviceClass = VOLUME)
		State<Double> volume;
	}
}
