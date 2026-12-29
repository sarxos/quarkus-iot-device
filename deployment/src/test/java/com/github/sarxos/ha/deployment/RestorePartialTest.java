package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.testdevice.TestBoiler.COMFORT;
import static com.github.sarxos.ha.deployment.testdevice.TestBoiler.ECO;
import static com.github.sarxos.ha.deployment.testdevice.TestBoiler.ID;
import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;

import org.eclipse.microprofile.reactive.messaging.spi.Connector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.testdevice.TestBoiler;
import com.github.sarxos.ha.deployment.testdevice.TestLamp;
import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.QuarkusExtensionTest;
import io.smallrye.reactive.messaging.memory.TestingConnector;
import jakarta.inject.Inject;


/**
 * The broker has a retained value only for the comfort temperature, for example because the eco
 * temperature is new in this version of the boiler. The boiler waits for the eco temperature
 * until the restore window ends. Then the comfort temperature is restored alone, and the eco
 * temperature publishes its initial value.
 */
class RestorePartialTest {

	/**
	 * The default restore window, see {@code quarkus.iot-device.mqtt.restore-window}.
	 */
	private static final Duration RESTORE_WINDOW = Duration.ofSeconds(3);

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root
			.addClasses(
				TestBoiler.class,
				TestLamp.class,
				RetainedStates.class)
			.addAsResource(RetainedStates.RESTORE_CONFIG, RetainedStates.CONFIG_RESOURCE));

	@Inject
	@Connector(TestingConnector.CONNECTOR)
	TestingConnector mqtt;

	@Inject
	DeviceProbe<TestBoiler> boiler;

	@Inject
	DeviceProbe<TestLamp> lamp;

	@Test
	void test_restoresReceivedValuesWhenWindowEnds() {

		RetainedStates.deliver(mqtt, ID, COMFORT, "24");
		RetainedStates.deliver(mqtt, TestLamp.ID, TestLamp.BRIGHTNESS, "80");

		await()
			.atMost(ofSeconds(5))
			.until(() -> lamp.<Double> get(TestLamp.BRIGHTNESS) == 80.0);

		// The boiler has the comfort temperature, but it waits for the eco temperature. Nothing is
		// restored and nothing is published yet.

		boiler
			.expect(COMFORT, 21.0)
			.expect(ECO, 17.0);

		assertThat(RetainedStates.published(mqtt, ID, COMFORT)).isEmpty();
		assertThat(RetainedStates.published(mqtt, ID, ECO)).isEmpty();

		boiler
			.advance(RESTORE_WINDOW)
			.expect(COMFORT, 24.0)
			.expect(ECO, 17.0);

		assertThat(RetainedStates.published(mqtt, ID, COMFORT)).containsOnly("24");
		assertThat(RetainedStates.published(mqtt, ID, ECO)).containsOnly("17");
	}
}
