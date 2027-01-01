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
 * The broker sends retained values in an order it selects. Here the eco temperature 22 comes
 * before the comfort temperature 24. Alone, eco 22 is above the initial comfort 21 and breaks the
 * rule of the boiler. Together with comfort 24 it keeps the rule. The values are collected and
 * restored together when the last one comes, so both take effect without a wait for the end of
 * the restore window.
 */
class RestoreOrderTest {

	private static final String INITIALIZING = "com.github.sarxos.ha.runtime.Initializing";

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root
			.addClasses(TestBoiler.class, RetainedStates.class)
			.addAsResource(RetainedStates.RESTORE_CONFIG, RetainedStates.CONFIG_RESOURCE))
		.setLogRecordPredicate(record -> INITIALIZING.equals(record.getLoggerName()))
		.assertLogRecords(records -> assertThat(records)
			.extracting(LogRecord::getLevel)
			.doesNotContain(Level.WARNING));

	@Inject
	@Connector(TestingConnector.CONNECTOR)
	TestingConnector mqtt;

	@Inject
	DeviceProbe<TestBoiler> probe;

	@Test
	void test_restoresValuesTogetherInAnyOrder() {

		RetainedStates.deliver(mqtt, ID, ECO, "22");
		RetainedStates.deliver(mqtt, ID, COMFORT, "24");

		await()
			.atMost(ofSeconds(5))
			.until(() -> probe.<Double> get(ECO) == 22.0);

		probe.expect(COMFORT, 24.0);

		// While the boiler waited for the comfort temperature, the retained eco temperature was
		// not overwritten with 17. After the restore, the state can come twice, from the change
		// and from the restore, with the same value.

		assertThat(RetainedStates.published(mqtt, ID, ECO)).containsOnly("22");
		assertThat(RetainedStates.published(mqtt, ID, COMFORT)).containsOnly("24");
	}
}
