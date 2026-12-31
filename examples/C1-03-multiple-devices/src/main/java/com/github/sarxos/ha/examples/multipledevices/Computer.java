package com.github.sarxos.ha.examples.multipledevices;

import static java.lang.Math.round;
import static java.lang.management.ManagementFactory.getPlatformMXBean;

import java.io.File;

import com.sun.management.OperatingSystemMXBean;

import jakarta.inject.Singleton;


/**
 * Measures the computer that the application runs on. It is one bean, and both devices read it. It
 * knows nothing about them or about Home Assistant.
 */
@Singleton
public class Computer {

	/**
	 * The working directory of the application. Its disk is the one that we measure. The field is not
	 * static, because a native executable gets the values of static fields when it is built, and then
	 * it would look for a directory of the machine that built it.
	 */
	private final File disk = new File(".").getAbsoluteFile();

	private final OperatingSystemMXBean system = getPlatformMXBean(OperatingSystemMXBean.class);

	/**
	 * Measures how busy the processor is.
	 *
	 * @return Used power of the processor in percent
	 */
	public long processorUsage() {
		return round(100 * system.getCpuLoad());
	}

	/**
	 * Measures how full the disk is.
	 *
	 * @return Used space of the disk in percent
	 */
	public long diskUsage() {

		final var total = disk.getTotalSpace();
		final var free = disk.getUsableSpace();
		final var used = total - free;

		return round(100.0 * used / total);
	}
}
