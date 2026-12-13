package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.testdevice.TestGauge.LEVEL;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.testdevice.TestGauge;
import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.inject.Inject;
import jakarta.validation.ValidationException;


/**
 * A rule of a device can fail with an exception instead of a violation. The command then does
 * not take effect - the entity keeps its old value, and the exception goes to the caller.
 */
class ValidationFailureTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(TestGauge.class));

	@Inject
	DeviceProbe<TestGauge> probe;

	@Test
	void test_keepsOldValueWhenValidationFails() {

		assertThatThrownBy(() -> probe.command(LEVEL, "13"))
			.isInstanceOf(ValidationException.class);

		probe.expect(LEVEL, 10.0);
	}
}
