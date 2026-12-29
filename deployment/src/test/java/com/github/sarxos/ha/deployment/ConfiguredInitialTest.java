package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

import org.apache.commons.lang3.exception.ExceptionUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.State;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.enterprise.inject.spi.DefinitionException;


/**
 * The build checks only an initial value declared in the annotation. An initial value from the
 * configuration is known only at runtime, so a value outside the range fails the start.
 */
class ConfiguredInitialTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Heater.class))
		.overrideConfigKey("quarkus.iot-device.entities.target.initial", "99")
		.assertException(ConfiguredInitialTest::assertOutsideRange);

	@Test
	void test_failsStart() {
		fail("The start must fail, so this method is never called.");
	}

	/**
	 * Finds the cause by class name, because the application and the test load
	 * {@link DefinitionException} with different class loaders.
	 */
	private static void assertOutsideRange(final Throwable failure) {

		final var cause = ExceptionUtils
			.getThrowableList(failure)
			.stream()
			.filter(ConfiguredInitialTest::isDefinitionException)
			.findFirst();

		assertThat(cause)
			.as(() -> "Expected DefinitionException in " + failure)
			.isPresent();

		final var message = cause
			.get()
			.getMessage();

		assertThat(message).contains("Initial value 99.0 of number target is outside its range");
	}

	private static boolean isDefinitionException(final Throwable throwable) {

		final var name = throwable
			.getClass()
			.getName();

		return name.equals(DefinitionException.class.getName());
	}

	@HaDevice(name = "Heater")
	static class Heater {

		@Numeric(
			name = "Target",
			min = 5,
			max = 30,
			initial = 21)
		State<Double> target;
	}
}
