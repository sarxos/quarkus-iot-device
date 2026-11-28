package com.github.sarxos.ha.examples.monitor;

import static java.lang.Runtime.getRuntime;

import java.time.Duration;
import java.time.Instant;

import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Tick;
import com.github.sarxos.ha.api.TimeService;

import io.quarkus.runtime.Startup;
import jakarta.annotation.PostConstruct;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Writes the {@link SystemMonitor} sensors on ticks.
 * <p>
 * A {@link Tick} is fired once per {@code ha.tick.period}, one second by default. Domain code
 * observes ticks instead of declaring its own scheduled methods, so a test can move time and fire
 * ticks on demand. Uptime is cheap to compute and changes every second, so it is written on every
 * tick. Free memory is sampled less often, with {@link Tick#every(Duration)}.
 * <p>
 * Setting a sensor is a plain {@link State#set(Object)}. The framework
 * publishes the new value to Home Assistant only when it differs from the previous one.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Startup
@Singleton
public class SystemSampler {

	/**
	 * How often free memory is sampled.
	 */
	static final Duration MEMORY_INTERVAL = Duration.ofSeconds(10);

	private static final long BYTES_PER_MIB = 1024 * 1024;

	@Inject
	SystemMonitor device;

	@Inject
	TimeService time;

	private Instant startedAt;

	/**
	 * Remembers when the application started. Time comes from {@link TimeService}, never from
	 * {@link Instant#now()}, so tests control it.
	 */
	@PostConstruct
	void rememberStart() {
		startedAt = time.now();
	}

	void sample(@Observes final Tick tick) {

		sampleUptime(tick);

		if (tick.every(MEMORY_INTERVAL)) {
			sampleFreeMemory();
		}
	}

	private void sampleUptime(final Tick tick) {

		final var uptime = Duration
			.between(startedAt, tick.at())
			.toSeconds();

		device.uptime.set(uptime);
	}

	private void sampleFreeMemory() {

		final var runtime = getRuntime();
		final var freeBytes = runtime.freeMemory();
		final var freeMiB = freeBytes / BYTES_PER_MIB;

		device.freeMemory.set(freeMiB);
	}
}
