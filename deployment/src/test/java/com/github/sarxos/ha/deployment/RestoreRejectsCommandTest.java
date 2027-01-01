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
import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.QuarkusExtensionTest;
import io.smallrye.reactive.messaging.memory.TestingConnector;
import jakarta.inject.Inject;


/**
 * The gauge rejects commands while it waits for its value from before the restart. Home Assistant
 * gets the event of the rejected command, but not the initial level. That level would overwrite the
 * value on the broker that the gauge still has to restore.
 */
class RestoreRejectsCommandTest {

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
	void test_rejectsCommandUntilValueComes() {

		RetainedStates.deliverCommand(mqtt, ID, LEVEL, "20");

		await()
			.atMost(ofSeconds(5))
			.untilAsserted(() -> assertThat(RetainedStates.publishedTo(mqtt, EVENTS))
				.singleElement()
				.asString()
				.contains("\"value\":\"20\"", "\"source\":\"mqtt\"", "The device is initializing"));

		RetainedStates.deliver(mqtt, ID, LEVEL, "15");

		await()
			.atMost(ofSeconds(5))
			.until(() -> probe.<Double> get(LEVEL) == 15.0);

		probe
			.accept(LEVEL, "30")
			.expect(LEVEL, 30.0);

		assertThat(RetainedStates.published(mqtt, ID, LEVEL)).doesNotContain("10", "20");
	}
}
