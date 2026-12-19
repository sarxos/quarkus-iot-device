package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.testdevice.TestHeater.ID;
import static com.github.sarxos.ha.deployment.testdevice.TestHeater.LEVEL;
import static com.github.sarxos.ha.deployment.testdevice.TestHeater.POWER;
import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;

import org.eclipse.microprofile.reactive.messaging.spi.Connector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.testdevice.TestHeater;
import com.github.sarxos.ha.deployment.testdevice.TestLamp;
import com.github.sarxos.ha.runtime.CommandResult;
import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.QuarkusExtensionTest;
import io.smallrye.reactive.messaging.memory.TestingConnector;
import jakarta.inject.Inject;


/**
 * The broker has a retained state only for the switch of the heater, and no value for its number
 * entity, for example because the number is new in this version. The switch is not restored, and
 * its state does not end the restore of the heater. The commands of the heater wait until the
 * restore window ends, because the number got no value. Then they take effect, and the number
 * keeps its initial value.
 */
class RestoreSwitchStateTest {

	/**
	 * The default restore window, see {@code ha.mqtt.restore-window}.
	 */
	private static final Duration RESTORE_WINDOW = Duration.ofSeconds(3);

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root
			.addClasses(
				TestHeater.class,
				TestLamp.class,
				RetainedStates.class)
			.addAsResource(RetainedStates.RESTORE_CONFIG, RetainedStates.CONFIG_RESOURCE));

	@Inject
	@Connector(TestingConnector.CONNECTOR)
	TestingConnector mqtt;

	@Inject
	DeviceProbe<TestHeater> heater;

	@Inject
	DeviceProbe<TestLamp> lamp;

	@Test
	void test_switchStateDoesNotEndRestore() {

		RetainedStates.deliver(mqtt, ID, POWER, "ON");
		RetainedStates.deliver(mqtt, TestLamp.ID, TestLamp.BRIGHTNESS, "80");

		// The application takes the retained values one after the other. When the lamp is
		// restored, the switch state of the heater is already taken.

		await()
			.atMost(ofSeconds(5))
			.until(() -> lamp.<Double> get(TestLamp.BRIGHTNESS) == 80.0);

		// The switch state is not restored, and the commands of the heater wait.

		heater.expect(POWER, false);

		assertThat(heater.command(POWER, "ON")).isInstanceOf(CommandResult.Queued.class);

		heater
			.expect(POWER, false)
			.advance(RESTORE_WINDOW)
			.expect(POWER, true)
			.expect(LEVEL, 50.0);

		assertThat(RetainedStates.published(mqtt, ID, LEVEL)).containsOnly("50");
	}
}
