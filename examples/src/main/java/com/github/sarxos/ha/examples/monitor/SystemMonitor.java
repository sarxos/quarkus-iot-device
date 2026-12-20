package com.github.sarxos.ha.examples.monitor;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sample;
import com.github.sarxos.ha.api.Sensor;
import static com.github.sarxos.ha.api.SensorDeviceClass.DATA_SIZE;
import static com.github.sarxos.ha.api.SensorDeviceClass.DURATION;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.StateClass;
import static com.github.sarxos.ha.api.StateClass.MEASUREMENT;
import static com.github.sarxos.ha.api.StateClass.TOTAL_INCREASING;


/**
 * Example 1 - the smallest useful device. It has two read-only sensors and no logic of its own.
 * The framework reads the values from {@link SystemInfo}, every period given in {@code every}.
 * <p>
 * The class only declares what Home Assistant will see. Each injected {@link State} field becomes
 * one entity. The field name, in snake case, is the entity identifier, so {@code freeMemory}
 * becomes {@code free_memory}. The annotation on the field gives the entity kind and how Home
 * Assistant displays it.
 *
 * @author Bartosz Firyn (sarxos)
 * @see SystemInfo
 */
@HaDevice(
	id = "system_monitor",
	name = "System Monitor",
	manufacturer = "MOM S.A.",
	model = "MOM-001-SYSMON")
public class SystemMonitor {

	/**
	 * Seconds since the application started. Uptime only grows, and drops to zero on restart,
	 * which is exactly what {@link StateClass#TOTAL_INCREASING} means.
	 */
	@Sensor(
		name = "Uptime",
		unit = "s",
		deviceClass = DURATION,
		stateClass = TOTAL_INCREASING,
		every = "1s")
	State<Long> uptime = Sample.of(SystemInfo::uptime);

	/**
	 * Free heap memory of the JVM. It goes up and down, so it is a plain measurement. It does not
	 * need to be read every second, so it is read every ten seconds.
	 */
	@Sensor(
		name = "Free memory",
		unit = "MiB",
		deviceClass = DATA_SIZE,
		stateClass = MEASUREMENT,
		every = "10s")
	State<Long> freeMemory = Sample.of(SystemInfo::freeMemory);
}
