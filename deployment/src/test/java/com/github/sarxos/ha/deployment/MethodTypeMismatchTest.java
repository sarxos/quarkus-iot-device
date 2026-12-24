package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.fail;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.deployment.errors.EntityTypeMismatchException;

import io.quarkus.test.QuarkusExtensionTest;


/**
 * A sensor method whose return type the sensor cannot hold fails the build.
 */
class MethodTypeMismatchTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Probe.class))
		.assertException(ModelErrors.expectAll(
			EntityTypeMismatchException.class,
			"Probe#ping() returns void",
			"Probe#names() returns List<String>",
			"@Sensor accepts only Double, Integer, Long, String, or their primitive types"));

	@Test
	void test_failsBuild() {
		fail("The build must fail, so this method is never called.");
	}

	@HaDevice(name = "Probe")
	static class Probe {

		@Sampling(every = "1s")
		@Sensor(name = "Ping")
		void ping() {
			// Nothing to return.
		}

		@Sampling(every = "1s")
		@Sensor(name = "Names")
		List<String> names() {
			return List.of();
		}
	}
}
