package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.testdevice.TestGauge.ID;
import static com.github.sarxos.ha.deployment.testdevice.TestGauge.LEVEL;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.logging.Level;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.testdevice.TestGauge;
import com.github.sarxos.ha.runtime.CommandBuffer;
import com.github.sarxos.ha.runtime.CommandResult;
import com.github.sarxos.ha.runtime.DeviceRegistry;
import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.inject.Inject;


/**
 * A command waits in the buffer, and fails with an exception when the buffer is flushed, because
 * a validation method of the device throws. The failure is logged, and the next commands from
 * the buffer still take effect. Then the buffer closes, and new commands take effect at once.
 */
class CommandBufferFailureTest {

	private static final Duration TIMEOUT = Duration.ofSeconds(5);

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(TestGauge.class))
		.setLogRecordPredicate(record -> CommandBuffer.class
			.getName()
			.equals(record.getLoggerName()))
		.assertLogRecords(records -> assertThat(records)
			.filteredOn(record -> Level.SEVERE.equals(record.getLevel()))
			.singleElement()
			.satisfies(record -> assertThat(record.getParameters()).contains("13")));

	@Inject
	DeviceRegistry registry;

	@Inject
	DeviceProbe<TestGauge> probe;

	@Test
	void test_flushContinuesAfterFailedCommand() {

		final var buffer = registry.bufferCommands(ID, TIMEOUT);

		assertThat(probe.command(LEVEL, "13")).isInstanceOf(CommandResult.Queued.class);
		assertThat(probe.command(LEVEL, "20")).isInstanceOf(CommandResult.Queued.class);

		buffer.close();

		probe
			.expect(LEVEL, 20.0)
			.accept(LEVEL, "30")
			.expect(LEVEL, 30.0);

		assertThat(registry.findCommandBuffer(ID)).isNull();
	}
}
