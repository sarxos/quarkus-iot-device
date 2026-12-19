package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.testdevice.TestGauge.ID;
import static com.github.sarxos.ha.deployment.testdevice.TestGauge.LEVEL;
import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.util.logging.Level;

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
 * Commands wait while the gauge restores its value. When the value comes, the waiting commands
 * take effect. The first one fails with an exception, because a validation method of the gauge
 * throws. The failure is logged, and the next command still takes effect. Then the gauge runs,
 * and new commands take effect at once.
 */
class RestoreQueueFailureTest {

	private static final String RESTORING = "com.github.sarxos.ha.runtime.Restoring";

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root
			.addClasses(TestGauge.class, RetainedStates.class)
			.addAsResource(RetainedStates.RESTORE_CONFIG, RetainedStates.CONFIG_RESOURCE))
		.setLogRecordPredicate(record -> RESTORING.equals(record.getLoggerName()))
		.assertLogRecords(records -> assertThat(records)
			.filteredOn(record -> Level.SEVERE.equals(record.getLevel()))
			.singleElement()
			.satisfies(record -> assertThat(record.getParameters()).contains("13")));

	@Inject
	@Connector(TestingConnector.CONNECTOR)
	TestingConnector mqtt;

	@Inject
	DeviceProbe<TestGauge> probe;

	@Test
	void test_queueContinuesAfterFailedCommand() {

		assertThat(probe.command(LEVEL, "13")).isInstanceOf(CommandResult.Queued.class);
		assertThat(probe.command(LEVEL, "20")).isInstanceOf(CommandResult.Queued.class);

		RetainedStates.deliver(mqtt, ID, LEVEL, "15");

		await()
			.atMost(ofSeconds(5))
			.until(() -> probe.<Double> get(LEVEL) == 20.0);

		probe
			.accept(LEVEL, "30")
			.expect(LEVEL, 30.0);
	}
}
