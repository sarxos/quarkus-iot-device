package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.Computing;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.deployment.errors.InvalidSamplingPeriodException;

import io.quarkus.test.QuarkusExtensionTest;


/**
 * A sensor method with a wrong {@code @Sampling(every = ...)} fails the build - a text that is
 * not a period, a negative period and a zero period. A sensor method with {@code @Computing} has
 * no period, so it does not fail the build.
 */
class InvalidSamplingPeriodTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Probe.class))
		.assertException(ModelErrors.expectAll(
			InvalidSamplingPeriodException.class,
			"Probe#garbled() has @Sampling(every = \"soon\"), which is not a positive period",
			"Probe#negative() has @Sampling(every = \"-5s\"), which is not a positive period",
			"Probe#zero() has @Sampling(every = \"0s\"), which is not a positive period"));

	@Test
	void test_failsBuild() {
		fail("The build must fail, so this method is never called.");
	}

	@HaDevice(name = "Probe")
	static class Probe {

		@Computing
		@Sensor(name = "Computed")
		long computed() {
			return 0;
		}

		@Sampling(every = "soon")
		@Sensor(name = "Garbled")
		long garbled() {
			return 0;
		}

		@Sampling(every = "-5s")
		@Sensor(name = "Negative")
		long negative() {
			return 0;
		}

		@Sampling(every = "0s")
		@Sensor(name = "Zero")
		long zero() {
			return 0;
		}
	}
}
