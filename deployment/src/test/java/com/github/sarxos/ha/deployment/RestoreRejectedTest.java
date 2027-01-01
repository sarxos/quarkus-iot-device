package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.testdevice.TestBoiler.COMFORT;
import static com.github.sarxos.ha.deployment.testdevice.TestBoiler.ECO;
import static com.github.sarxos.ha.deployment.testdevice.TestBoiler.ID;
import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.util.logging.Level;
import java.util.logging.LogRecord;

import org.eclipse.microprofile.reactive.messaging.spi.Connector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.testdevice.TestBoiler;
import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.QuarkusExtensionTest;
import io.smallrye.reactive.messaging.memory.TestingConnector;
import jakarta.inject.Inject;


/**
 * The retained values break the rule of the boiler together - eco 19 is above comfort 18. This
 * happens when a new version of the device has other rules than the version that published the
 * values. No value takes effect, the boiler keeps its initial values, a warning goes to the log,
 * and the initial values are published, so Home Assistant shows what the boiler really uses.
 */
class RestoreRejectedTest {

	private static final String INITIALIZING = "com.github.sarxos.ha.runtime.Initializing";

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root
			.addClasses(TestBoiler.class, RetainedStates.class)
			.addAsResource(RetainedStates.RESTORE_CONFIG, RetainedStates.CONFIG_RESOURCE))
		.setLogRecordPredicate(record -> INITIALIZING.equals(record.getLoggerName()))
		.assertLogRecords(records -> assertThat(records)
			.filteredOn(record -> Level.WARNING.equals(record.getLevel()))
			.singleElement()
			.extracting(LogRecord::getMessage)
			.asString()
			.contains("retained by the broker were rejected"));

	@Inject
	@Connector(TestingConnector.CONNECTOR)
	TestingConnector mqtt;

	@Inject
	DeviceProbe<TestBoiler> probe;

	@Test
	void test_keepsInitialValuesWhenRejected() {

		RetainedStates.deliver(mqtt, ID, COMFORT, "18");
		RetainedStates.deliver(mqtt, ID, ECO, "19");

		await()
			.atMost(ofSeconds(5))
			.until(() -> !RetainedStates.published(mqtt, ID, ECO).isEmpty());

		probe
			.expect(COMFORT, 21.0)
			.expect(ECO, 17.0);

		assertThat(RetainedStates.published(mqtt, ID, COMFORT)).containsExactly("21");
		assertThat(RetainedStates.published(mqtt, ID, ECO)).containsExactly("17");
	}
}
