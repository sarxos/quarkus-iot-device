package com.github.sarxos.ha.api;

import static com.github.sarxos.ha.api.SensorDeviceClass.DATA_SIZE;
import static com.github.sarxos.ha.api.SensorDeviceClass.DURATION;
import static com.github.sarxos.ha.api.StateClass.MEASUREMENT;
import static com.github.sarxos.ha.api.StateClass.TOTAL_INCREASING;

import java.lang.management.ManagementFactory;
import java.time.Duration;


/**
 * Mixin with diagnostic sensors of the application. A device that implements this interface gets
 * the entities {@code uptime} and {@code free_memory} without any code of its own. The framework
 * calls the methods every minute.
 *
 * <pre>
 * &#64;HaDevice(name = "Beczkochron")
 * public class Beczkochron implements Diagnostics {
 *     ...
 * }
 * </pre>
 *
 * @author Bartosz Firyn (sarxos)
 */
public interface Diagnostics {

	/**
	 * Seconds since the application started. The value drops to zero on restart, which is what
	 * {@link StateClass#TOTAL_INCREASING} means.
	 *
	 * @return Uptime in seconds
	 */
	@Sampling(every = "60s")
	@Sensor(
		name = "Uptime",
		unit = "s",
		deviceClass = DURATION,
		stateClass = TOTAL_INCREASING)
	default long uptime() {

		final var uptimeMillis = ManagementFactory
			.getRuntimeMXBean()
			.getUptime();

		return Duration
			.ofMillis(uptimeMillis)
			.toSeconds();
	}

	/**
	 * Free heap memory of the application.
	 *
	 * @return Free memory in MiB
	 */
	@Sampling(every = "60s")
	@Sensor(
		name = "Free memory",
		unit = "MiB",
		deviceClass = DATA_SIZE,
		stateClass = MEASUREMENT)
	default long freeMemory() {

		final var freeBytes = Runtime
			.getRuntime()
			.freeMemory();

		// One MiB is 1024 * 1024 bytes.

		return freeBytes / (1024 * 1024);
	}
}
