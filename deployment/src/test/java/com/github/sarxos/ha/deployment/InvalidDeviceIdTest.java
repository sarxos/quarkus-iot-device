package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.deployment.errors.InvalidDeviceIdException;

import io.quarkus.test.QuarkusExtensionTest;


/**
 * A device id that is not made of lower case letters, digits and single underscores fails the
 * build, with an id that Home Assistant would make from it as a suggestion. This covers a declared
 * id, also one with an underscore at the end or longer than 64 characters, and an id made from a
 * class name with Polish letters. A default id made from a plain class name never fails.
 */
class InvalidDeviceIdTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Dashed.class, Trailing.class, Żarówka.class, TooLong.class, DefaultId.class))
		.assertException(ModelErrors
			.expectAll(
				InvalidDeviceIdException.class,
				"Dashed has id = \"Garden-Pump 2\", which is not made of at most 64 lower case letters",
				"Use an id such as \"garden_pump_2\"",
				"Trailing has id = \"tank_\"",
				"Use an id such as \"tank\"",
				"Żarówka has no id, so its id \"żarówka\" comes from the class name",
				"Set @HaDevice(id = \"zarowka\") or rename the class",
				"TooLong has id = \"%s\"".formatted(TooLong.ID),
				"Use an id such as \"%s\"".formatted(TooLong.ID.substring(0, 64)))
			.andThen(ModelErrors.expectNone(InvalidDeviceIdException.class, "DefaultId")));

	@Test
	void test_failsBuild() {
		fail("The build must fail, so this method is never called.");
	}

	@HaDevice(
		id = "Garden-Pump 2",
		name = "Garden pump")
	static class Dashed {

		@Switch(name = "Pump")
		State<Boolean> pump;
	}

	@HaDevice(
		id = "tank_",
		name = "Tank")
	static class Trailing {

		@Switch(name = "Pump")
		State<Boolean> pump;
	}

	@HaDevice(name = "Żarówka")
	static class Żarówka {

		@Switch(name = "Lamp")
		State<Boolean> lamp;
	}

	@HaDevice(
		id = TooLong.ID,
		name = "Too long")
	static class TooLong {

		static final String ID = "very_long_device_id_that_goes_on_and_on_beyond_sixty_four_characters";

		@Switch(name = "Pump")
		State<Boolean> pump;
	}

	@HaDevice(name = "Default id")
	static class DefaultId {

		@Switch(name = "Pump")
		State<Boolean> pump;
	}
}
