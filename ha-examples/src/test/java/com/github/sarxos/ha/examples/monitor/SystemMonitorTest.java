package com.github.sarxos.ha.examples.monitor;

import static com.github.sarxos.ha.examples.monitor.SystemSampler.MEMORY_INTERVAL;
import static java.time.Duration.ofSeconds;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;


/**
 * Sensors written on ticks. Time moves only when the test says so, so ten seconds of uptime take
 * a few milliseconds and the result is exact.
 */
@QuarkusTest
class SystemMonitorTest {

	@Inject
	DeviceProbe<SystemMonitor> probe;

	@Test
	void test_uptimeGrowsWithTime() {

		probe.tick();

		final long before = probe.get("uptime");

		probe
			.advance(ofSeconds(10))
			.expect("uptime", before + 10);
	}

	@Test
	void test_freeMemoryIsSampledEveryInterval() {

		probe.advance(MEMORY_INTERVAL);

		final Long freeMemory = probe.get("free_memory");

		assertNotNull(freeMemory);
		assertTrue(freeMemory > 0);
	}
}
