package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.testdevice.TestBoiler.ECO;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.logging.Level;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.testdevice.TestBoiler;
import com.github.sarxos.ha.runtime.CommandResult;
import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.inject.Inject;


/**
 * The broker has no values for the boiler, for example on the first start. A command waits while
 * the boiler restores, and takes effect when the restore window ends. This is the normal end of
 * the restore, so there is no warning. After that, new commands take effect at once.
 */
class RestoreQueueDeadlineTest {

	private static final String RUNTIME = "com.github.sarxos.ha.runtime";

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root
			.addClasses(TestBoiler.class, RetainedStates.class)
			.addAsResource(RetainedStates.RESTORE_CONFIG, RetainedStates.CONFIG_RESOURCE))
		.setLogRecordPredicate(record -> record
			.getLoggerName()
			.startsWith(RUNTIME))
		.assertLogRecords(records -> assertThat(records)
			.filteredOn(record -> Level.WARNING.equals(record.getLevel()))
			.isEmpty());

	@Inject
	DeviceProbe<TestBoiler> probe;

	@Test
	void test_queuedCommandTakesEffectWhenWindowEnds() {

		assertThat(probe.command(ECO, "18")).isInstanceOf(CommandResult.Queued.class);

		probe
			.expect(ECO, 17.0)
			.advance(Duration.ofSeconds(2))
			.expect(ECO, 17.0)
			.advance(Duration.ofSeconds(1))
			.expect(ECO, 18.0)
			.accept(ECO, "19")
			.expect(ECO, 19.0);
	}
}
