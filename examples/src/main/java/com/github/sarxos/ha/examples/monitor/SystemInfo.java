package com.github.sarxos.ha.examples.monitor;

import java.time.Duration;
import java.time.Instant;

import com.github.sarxos.ha.api.TimeService;

import jakarta.annotation.PostConstruct;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Reads the state of the running application: how long it runs and how much memory is free. The
 * {@link SystemMonitor} sensors take their values from this bean.
 * <p>
 * It plays the role a hardware driver plays in the other examples, but it needs no simulator. The
 * JVM is the same in development, in tests and in production, and the time comes from
 * {@link TimeService}, which tests control.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
public class SystemInfo {

	/**
	 * Bytes in one MiB, 1024 * 1024.
	 */
	private static final long BYTES_PER_MIB = 1024 * 1024;

	@Inject
	TimeService time;

	/**
	 * Time of the start. The framework creates this bean at start, when it binds the sensors of
	 * {@link SystemMonitor}.
	 */
	private Instant startedAt;

	/**
	 * Remembers when the application started. Time comes from {@link TimeService}, never from
	 * {@link Instant#now()}, so tests control it.
	 */
	@PostConstruct
	void rememberStart() {
		startedAt = time.now();
	}

	/**
	 * Returns the time since the start.
	 *
	 * @return Uptime in whole seconds
	 */
	public long uptime() {
		return Duration
			.between(startedAt, time.now())
			.toSeconds();
	}

	/**
	 * Returns the free memory of the JVM heap.
	 *
	 * @return Free memory in whole MiB
	 */
	public long freeMemory() {

		final var freeBytes = Runtime
			.getRuntime()
			.freeMemory();

		return freeBytes / BYTES_PER_MIB;
	}
}
