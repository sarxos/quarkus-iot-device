package com.github.sarxos.ha.examples.monitor;

import static com.github.sarxos.ha.api.SensorDeviceClass.DATA_SIZE;
import static com.github.sarxos.ha.api.SensorDeviceClass.DURATION;
import static com.github.sarxos.ha.api.StateClass.MEASUREMENT;
import static com.github.sarxos.ha.api.StateClass.TOTAL_INCREASING;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.StateClass;

import io.quarkus.runtime.Startup;
import jakarta.inject.Singleton;


/**
 * Example 1 - the smallest useful device. It has two read-only sensors and no logic of its own.
 * {@link SystemSampler} writes the values.
 * <p>
 * The class only declares what Home Assistant will see. Each injected {@link State} field becomes
 * one entity. The field name, in snake case, is the entity identifier, so {@code freeMemory}
 * becomes {@code free_memory}. The annotation on the field gives the entity kind and how Home
 * Assistant displays it.
 *
 * @author Bartosz Firyn (sarxos)
 * @see SystemSampler
 */
@Startup
@Singleton
@HaDevice(
	id = "system_monitor",
	name = "System monitor",
	manufacturer = "ha-examples",
	model = "Example 1")
public class SystemMonitor {

	/**
	 * Seconds since the application started. Uptime only grows, and drops to zero on restart,
	 * which is exactly what {@link StateClass#TOTAL_INCREASING} means.
	 */
	@Sensor(
		name = "Uptime",
		unit = "s",
		deviceClass = DURATION,
		stateClass = TOTAL_INCREASING)
	State<Long> uptime;

	/**
	 * Free heap memory of the JVM. It goes up and down, so it is a plain measurement.
	 */
	@Sensor(
		name = "Free memory",
		unit = "MiB",
		deviceClass = DATA_SIZE,
		stateClass = MEASUREMENT)
	State<Long> freeMemory;
}
