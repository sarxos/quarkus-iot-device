package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.testdevice.TestBoiler.ECO;
import static com.github.sarxos.ha.deployment.testdevice.TestBoiler.ID;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.logging.Level;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.testdevice.TestBoiler;
import com.github.sarxos.ha.runtime.CommandResult;
import com.github.sarxos.ha.runtime.DeviceRegistry;
import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.inject.Inject;


/**
 * A command buffer that nobody closes, for example because the broker did not send all retained
 * values and the restore did not end. At the timeout the registry flushes the buffer itself, with
 * a warning, so the commands never wait without end. After the flush, new commands take effect at
 * once.
 */
class CommandBufferTimeoutTest {

	private static final Duration TIMEOUT = Duration.ofSeconds(5);

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(TestBoiler.class))
		.setLogRecordPredicate(record -> DeviceRegistry.class
			.getName()
			.equals(record.getLoggerName()))
		.assertLogRecords(records -> assertThat(records)
			.filteredOn(record -> Level.WARNING.equals(record.getLevel()))
			.singleElement()
			.satisfies(record -> assertThat(record.getMessage()).contains("until the timeout")));

	@Inject
	DeviceRegistry registry;

	@Inject
	DeviceProbe<TestBoiler> probe;

	@Test
	void test_flushesBufferAtTimeout() {

		registry.bufferCommands(ID, TIMEOUT);

		assertThat(probe.command(ECO, "18")).isInstanceOf(CommandResult.Queued.class);

		probe
			.expect(ECO, 17.0)
			.advance(TIMEOUT.minusSeconds(1))
			.expect(ECO, 17.0)
			.advance(Duration.ofSeconds(1))
			.expect(ECO, 18.0)
			.accept(ECO, "19")
			.expect(ECO, 19.0);
	}
}
