package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.deployment.errors.InvalidSamplingPeriodException;

import io.quarkus.test.QuarkusExtensionTest;


/**
 * A sensor with a wrong {@code every} fails the build - a sensor method with a text that is not a
 * period, with a negative period, and a sensor field with it. A sensor method without
 * {@code every} is a computed sensor, so it does not fail the build.
 */
class InvalidSamplingPeriodTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Probe.class))
		.assertException(ModelErrors.expectAll(
			InvalidSamplingPeriodException.class,
			"Probe#garbled() has every = \"soon\", which is not a positive period",
			"Probe#negative() has every = \"-5s\", which is not a positive period",
			"Probe#level has every = \"60s\", but the framework calls only sensor methods"));

	@Test
	void test_failsBuild() {
		fail("The build must fail, so this method is never called.");
	}

	@HaDevice(name = "Probe")
	static class Probe {

		@Sensor(
			name = "Level",
			every = "60s")
		State<Double> level;

		@Sensor(name = "Computed")
		long computed() {
			return 0;
		}

		@Sensor(
			name = "Garbled",
			every = "soon")
		long garbled() {
			return 0;
		}

		@Sensor(
			name = "Negative",
			every = "-5s")
		long negative() {
			return 0;
		}
	}
}
