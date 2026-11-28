package com.github.sarxos.ha.deployment;

import static org.junit.jupiter.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.Entity;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.deployment.errors.EntityTypeMismatchException;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Singleton;


/**
 * An observer whose change type differs from the entity value type would never be called, so it
 * fails the build.
 */
class ObserverTypeMismatchTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Lamp.class, LampController.class))
		.assertException(ModelErrors.expect(
			EntityTypeMismatchException.class,
			"LampController#onLamp()",
			"receives Changed<Double> for entity 'lamp', but the entity holds Boolean values",
			"Declare the parameter as Changed<Boolean>."));

	@Test
	void test_failsBuild() {
		fail("The build must fail, so this method is never called.");
	}

	@Singleton
	@HaDevice(name = "Lamp")
	static class Lamp {

		@Switch(name = "Lamp")
		State<Boolean> lamp;
	}

	@Singleton
	static class LampController {

		void onLamp(@Observes @Entity("lamp") final Changed<Double> change) {
			// Never called, the build fails.
		}
	}
}
