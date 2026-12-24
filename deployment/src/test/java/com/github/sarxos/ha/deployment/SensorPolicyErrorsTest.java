package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.Computing;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.deployment.errors.SensorPolicyException;

import io.quarkus.test.QuarkusExtensionTest;


/**
 * A wrong policy fails the build - a sensor method without a policy, a sensor method with both
 * policies, and a policy on a member that declares no entity.
 */
class SensorPolicyErrorsTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Probe.class))
		.assertException(ModelErrors.expectAll(
			SensorPolicyException.class,
			"$Probe#bare() has neither @Sampling nor @Computing",
			"$Probe#binaryBare() has neither @Sampling nor @Computing",
			"$Probe#both() has both @Sampling and @Computing",
			"Probe#orphanField has @Sampling, but it is not an entity",
			"Probe#orphanMethod() has @Computing, but it is not an entity"));

	@Test
	void test_failsBuild() {
		fail("The build must fail, so this method is never called.");
	}

	@HaDevice(name = "Probe")
	static class Probe {

		@Sampling(every = "1s")
		State<Double> orphanField;

		@Sensor(name = "Bare")
		long bare() {
			return 0;
		}

		@BinarySensor(name = "Binary bare")
		boolean binaryBare() {
			return false;
		}

		@Sampling(every = "1s")
		@Computing
		@Sensor(name = "Both")
		long both() {
			return 0;
		}

		@Computing
		long orphanMethod() {
			return 0;
		}
	}
}
