package com.github.sarxos.ha.examples.systemmonitor;

import static com.github.sarxos.ha.examples.systemmonitor.SystemMonitorMeta.Entities.FREE_MEMORY;
import static com.github.sarxos.ha.examples.systemmonitor.SystemMonitorMeta.Entities.UPTIME;
import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;


/**
 * Sensors sampled on ticks. Time moves only when the test says so, so ten seconds of uptime take
 * a few milliseconds and the result is exact.
 */
@QuarkusTest
class SystemMonitorTest {

	/**
	 * Value that a sample never gives, because free memory is never negative.
	 */
	private static final long STALE = -1;

	@Inject
	DeviceProbe<SystemMonitor> probe;

	@Test
	void test_uptimeGrowsWithTime() {

		probe.tick();

		final long before = probe.get(UPTIME);

		probe
			.advance(ofSeconds(10))
			.expect(UPTIME, before + 10);
	}

	@Test
	void test_freeMemoryIsSampledEveryTenSeconds() {

		// The first tick after start samples every entity, so the test starts after it. The tick
		// numbers are shared by all tests, so the test does not expect a sample on a given tick.
		// It marks the value as stale before each tick and counts the ticks that sample it again.

		probe.tick();

		var samples = 0;

		for (var tick = 0; tick < 20; tick++) {

			probe
				.set(FREE_MEMORY, STALE)
				.tick();

			final Long freeMemory = probe.get(FREE_MEMORY);

			if (freeMemory != STALE) {
				assertThat(freeMemory).isPositive();
				samples++;
			}
		}

		// Twenty ticks of one second hold exactly two periods of ten seconds.

		assertThat(samples).isEqualTo(2);
	}
}
