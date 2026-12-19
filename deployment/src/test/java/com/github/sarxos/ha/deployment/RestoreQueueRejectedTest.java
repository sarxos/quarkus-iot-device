package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.testdevice.TestGauge.ID;
import static com.github.sarxos.ha.deployment.testdevice.TestGauge.LEVEL;
import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import org.eclipse.microprofile.reactive.messaging.spi.Connector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.testdevice.TestGauge;
import com.github.sarxos.ha.runtime.CommandResult;
import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.QuarkusExtensionTest;
import io.smallrye.reactive.messaging.memory.TestingConnector;
import jakarta.inject.Inject;


/**
 * A command waits while the gauge restores its value. When the value comes, the command is
 * rejected, because it is out of range. Home Assistant gets the event of the rejected command,
 * also though the command was queued when it came.
 */
class RestoreQueueRejectedTest {

	private static final String EVENTS = "home/gauge/rejected_command/event";

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root
			.addClasses(TestGauge.class, RetainedStates.class)
			.addAsResource(RetainedStates.RESTORE_CONFIG, RetainedStates.CONFIG_RESOURCE));

	@Inject
	@Connector(TestingConnector.CONNECTOR)
	TestingConnector mqtt;

	@Inject
	DeviceProbe<TestGauge> probe;

	@Test
	void test_firesEventForQueuedCommandRejectedLater() {

		assertThat(probe.command(LEVEL, "150")).isInstanceOf(CommandResult.Queued.class);
		assertThat(RetainedStates.publishedTo(mqtt, EVENTS)).isEmpty();

		RetainedStates.deliver(mqtt, ID, LEVEL, "15");

		await()
			.atMost(ofSeconds(5))
			.untilAsserted(() -> assertThat(RetainedStates.publishedTo(mqtt, EVENTS))
				.singleElement()
				.asString()
				.contains("\"value\":\"150\"", "\"source\":\"probe\""));

		assertThat(probe.<Double> get(LEVEL)).isEqualTo(15.0);
	}
}
