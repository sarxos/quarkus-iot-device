package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.logging.Level;

import org.eclipse.microprofile.reactive.messaging.spi.Connector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.testdevice.TestBoiler;
import com.github.sarxos.ha.mqtt.MqttTransport;
import com.github.sarxos.ha.mqtt.Topics;
import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.QuarkusExtensionTest;
import io.smallrye.reactive.messaging.memory.TestingConnector;
import jakarta.inject.Inject;


/**
 * The removal of orphans is turned off. The broker keeps the discovery config of an entity that is
 * no longer in the code, and it stays there after the restore window ends, without a warning.
 */
class OrphanRemovalDisabledTest {

	private static final Duration RESTORE_WINDOW = Duration.ofSeconds(3);

	private static final String REMOVED_CONFIG = "homeassistant/sensor/boiler/old_probe/config";
	private static final String REMOVED_STATE = "home/boiler/old_probe/state";

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root
			.addClasses(TestBoiler.class, RetainedStates.class)
			.addAsResource(RetainedStates.RESTORE_CONFIG, RetainedStates.CONFIG_RESOURCE))
		.overrideConfigKey("quarkus.iot-device.home-assistant.remove-orphans", "false")
		.setLogRecordPredicate(record -> MqttTransport.class
			.getName()
			.equals(record.getLoggerName()))
		.assertLogRecords(records -> assertThat(records)
			.filteredOn(record -> Level.WARNING.equals(record.getLevel()))
			.isEmpty());

	@Inject
	@Connector(TestingConnector.CONNECTOR)
	TestingConnector mqtt;

	@Inject
	DeviceProbe<TestBoiler> probe;

	@Inject
	Topics topics;

	@Test
	void test_keepsOrphansWhenDisabled() {

		final var payload = """
			{"availability_topic": "%s", "state_topic": "%s"}"""
			.formatted(topics.availability(), REMOVED_STATE);

		RetainedStates.deliverConfig(mqtt, REMOVED_CONFIG, payload);

		probe.advance(RESTORE_WINDOW);

		assertThat(RetainedStates.publishedTo(mqtt, REMOVED_CONFIG)).isEmpty();
		assertThat(RetainedStates.publishedTo(mqtt, REMOVED_STATE)).isEmpty();
	}
}
