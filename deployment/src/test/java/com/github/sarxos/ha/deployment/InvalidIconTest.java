package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.deployment.errors.InvalidIconException;

import io.quarkus.test.QuarkusExtensionTest;


/**
 * An icon without the prefix of its set would be refused by Home Assistant, so it fails the build.
 */
class InvalidIconTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Barrel.class))
		.assertException(ModelErrors.expect(
			InvalidIconException.class,
			"Barrel#pump",
			"icon \"water-pump\"",
			"prefix:name"));

	@Test
	void test_failsBuild() {
		fail("The build must fail, so this method is never called.");
	}

	/**
	 * Device with a switch whose icon has no prefix.
	 */
	@HaDevice(name = "Barrel")
	static class Barrel {

		/**
		 * The pump, with a wrong icon. The right one is {@code mdi:water-pump}.
		 */
		@Switch(
			name = "Pump",
			icon = "water-pump")
		State<Boolean> pump;
	}
}
