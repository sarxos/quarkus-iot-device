package com.github.sarxos.ha.deployment;

import static org.junit.jupiter.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.deployment.errors.DuplicateEntityException;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.inject.Singleton;


/**
 * Two fields mapping to one entity identifier fail the build.
 */
class DuplicateEntityTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Barrel.class))
		.assertException(ModelErrors.expect(
			DuplicateEntityException.class,
			"Device barrel has 2 fields that map to the same entity liquid_level",
			"Barrel#liquidLevel",
			"Barrel#liquid_level"));

	@Test
	void test_failsBuild() {
		fail("The build must fail, so this method is never called.");
	}

	@Singleton
	@HaDevice(name = "Barrel")
	static class Barrel {

		@Sensor(name = "Level")
		State<Double> liquidLevel;

		@Sensor(name = "Level again")
		State<Double> liquid_level;
	}
}
