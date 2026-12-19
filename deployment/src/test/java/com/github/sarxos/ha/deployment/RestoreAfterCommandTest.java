package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.testdevice.TestBoiler.COMFORT;
import static com.github.sarxos.ha.deployment.testdevice.TestBoiler.ECO;
import static com.github.sarxos.ha.deployment.testdevice.TestBoiler.ID;
import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.util.logging.Level;

import org.eclipse.microprofile.reactive.messaging.spi.Connector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.testdevice.TestBoiler;
import com.github.sarxos.ha.deployment.testdevice.TestLamp;
import com.github.sarxos.ha.runtime.CommandResult;
import com.github.sarxos.ha.runtime.DeviceRegistry;
import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.QuarkusExtensionTest;
import io.smallrye.reactive.messaging.memory.TestingConnector;
import jakarta.inject.Inject;


/**
 * Commands that come during the restore window wait, and take effect after the restore, on top
 * of the restored values, in the order they came.
 * <p>
 * The background. When the application starts, it subscribes to the state topics. The broker
 * then sends the retained values of the number entities, one by one. These are the values from
 * before the restart. The application collects them per device, and restores all values of a
 * device together when the last one comes, or when the restore window ends (3 seconds by
 * default).
 * <p>
 * The problem. While the device waits for its values, a user can change it in Home Assistant, or
 * an automation can change it. The command comes on the command topic, through another channel
 * and on another thread than the retained values. If the command took effect at once, it would
 * be checked against the initial values, not the restored ones, so a correct command could be
 * rejected. And the restore would then overwrite the command with the older value from the
 * broker, without a message.
 * <p>
 * The rule. From the start until the restore of a device, the commands of the device wait in
 * a queue. After the restore, they take effect one by one, each in its own
 * transaction, in the order they came. The time is the natural order - the retained values are
 * from before the restart, the commands are newer. A command that the device rejects only gets a
 * warning in the log, and the next command still takes effect.
 * <p>
 * The test. The broker sends eco 16. The user sets eco 22, then eco 40, then eco 23. Eco 22 is
 * above the initial comfort 21, so at once it would be rejected. The broker then sends comfort
 * 24. The restore sets comfort 24 and eco 16, then eco 22 takes effect, eco 40 is outside the
 * range and is rejected, and eco 23 takes effect.
 */
class RestoreAfterCommandTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root
			.addClasses(
				TestBoiler.class,
				TestLamp.class,
				RetainedStates.class)
			.addAsResource(RetainedStates.RESTORE_CONFIG, RetainedStates.CONFIG_RESOURCE))
		.setLogRecordPredicate(record -> DeviceRegistry.class
			.getName()
			.equals(record.getLoggerName()))
		.assertLogRecords(records -> assertThat(records)
			.filteredOn(record -> Level.WARNING.equals(record.getLevel()))
			.singleElement()
			.satisfies(record -> assertThat(record.getParameters()).contains("40")));

	@Inject
	@Connector(TestingConnector.CONNECTOR)
	TestingConnector mqtt;

	@Inject
	DeviceProbe<TestBoiler> probe;

	@Inject
	DeviceProbe<TestLamp> lamp;

	@Test
	void test_appliesWaitingCommandsAfterRestore() {

		RetainedStates.deliver(mqtt, ID, ECO, "16");
		RetainedStates.deliver(mqtt, TestLamp.ID, TestLamp.BRIGHTNESS, "80");

		// The application takes the retained values on another thread. The lamp value comes after
		// the eco value, so when the lamp is restored, the boiler already has its eco value. The
		// commands of the boiler wait from the start.

		await()
			.atMost(ofSeconds(5))
			.until(() -> lamp.<Double> get(TestLamp.BRIGHTNESS) == 80.0);

		assertThat(probe.command(ECO, "22")).isInstanceOf(CommandResult.Queued.class);
		assertThat(probe.command(ECO, "40")).isInstanceOf(CommandResult.Queued.class);
		assertThat(probe.command(ECO, "23")).isInstanceOf(CommandResult.Queued.class);

		probe.expect(ECO, 17.0);

		RetainedStates.deliver(mqtt, ID, COMFORT, "24");

		await()
			.atMost(ofSeconds(5))
			.until(() -> probe.<Double> get(ECO) == 23.0);

		probe.expect(COMFORT, 24.0);

		// The retained eco temperature was never overwritten with the initial 17 before the
		// restore, and the last published value is the value the boiler uses.

		final var published = RetainedStates.published(mqtt, ID, ECO);

		assertThat(published).doesNotContain("17");
		assertThat(published).last().isEqualTo("23");
	}
}
