package com.github.sarxos.ha.examples.helloworld;

import static java.lang.Math.round;
import static java.lang.management.ManagementFactory.getPlatformMXBean;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.sun.management.OperatingSystemMXBean;


/**
 * Hello world - the smallest device, with one sensor. It is the example from the main README, so
 * keep both the same. It reads the load of the computer it runs on, so it needs no hardware and no
 * simulator.
 */
@HaDevice(
	name = "Hello world!",
	manufacturer = "sarxos",
	model = "HW-1")
public class HelloWorld {

	private final OperatingSystemMXBean system = getPlatformMXBean(OperatingSystemMXBean.class);

	/**
	 * Load of all processors of the computer, read every 5 seconds. The JDK gives it as a fraction
	 * from 0 to 1, measured since the previous reading. Whole percents are enough here, and Home
	 * Assistant displays them without a long decimal part.
	 *
	 * @return System load in percent, from 0 to 100
	 */
	@Sampling(every = "5s")
	@Sensor(
		name = "System load",
		unit = "%",
		icon = "mdi:cpu-64-bit")
	long systemLoad() {
		return round(100 * system.getCpuLoad());
	}
}
