package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.deployment.errors.AmbiguousEntityIdException;

import io.quarkus.test.QuarkusExtensionTest;


/**
 * Entities of different devices that get the same Home Assistant id fail the build. Device
 * {@code tank} with entity {@code level_max} and device {@code tank_level} with entity {@code max}
 * both give {@code tank_level_max}. The rule looks at the id without the component, because the
 * unique id in discovery has no component either. A plain entity of the same devices passes.
 */
class AmbiguousEntityIdTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Tank.class, TankLevel.class))
		.assertException(ModelErrors
			.expectAll(
				AmbiguousEntityIdException.class,
				"get the same Home Assistant id \"tank_level_max\"",
				"entity level_max of device tank",
				"entity max of device tank_level")
			.andThen(ModelErrors.expectNone(AmbiguousEntityIdException.class, "pump")));

	@Test
	void test_failsBuild() {
		fail("The build must fail, so this method is never called.");
	}

	@HaDevice(
		id = "tank",
		name = "Tank")
	static class Tank {

		@Sensor(name = "Highest level")
		State<Double> levelMax;

		@Switch(name = "Pump")
		State<Boolean> pump;
	}

	@HaDevice(
		id = "tank_level",
		name = "Tank level")
	static class TankLevel {

		@Switch(name = "Max")
		State<Boolean> max;

		@Switch(name = "Pump")
		State<Boolean> pump;
	}
}
