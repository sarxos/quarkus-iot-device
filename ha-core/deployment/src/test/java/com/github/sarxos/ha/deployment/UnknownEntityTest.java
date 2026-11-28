package com.github.sarxos.ha.deployment;

import static org.junit.jupiter.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.Entity;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.deployment.errors.UnknownEntityException;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Singleton;


/**
 * A typo in {@link Entity} fails the build and names the observer.
 */
class UnknownEntityTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Lamp.class, LampController.class))
		.assertException(ModelErrors.expect(
			UnknownEntityException.class,
			"LampController#onLamp()",
			"'lmap'",
			"Known entities are: lamp."));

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

		void onLamp(@Observes @Entity("lmap") final Changed<Boolean> change) {
			// Never called, the build fails.
		}
	}
}
