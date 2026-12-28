package com.github.sarxos.ha.examples.laptop;

import static com.github.sarxos.ha.examples.laptop.SystemFilesUtils.readFirstLine;
import static com.github.sarxos.ha.examples.laptop.SystemFilesUtils.readLines;
import static java.lang.Math.round;
import static java.lang.management.ManagementFactory.getPlatformMXBean;
import static org.apache.commons.lang3.StringUtils.getDigits;
import static org.apache.commons.lang3.StringUtils.substringBefore;

import java.nio.file.Path;
import java.util.List;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import com.sun.management.OperatingSystemMXBean;

import jakarta.inject.Singleton;


/**
 * The computer the application runs on - how long it runs, how busy it is and how much memory is
 * free. Linux provides the uptime and the memory as text files in {@code /proc}, and the JDK
 * measures the load.
 */
@Singleton
public class Computer {

	/**
	 * Label of the line with the size of the memory in {@code /proc/meminfo}.
	 */
	private static final String TOTAL = "MemTotal:";

	/**
	 * Label of the line with the memory that programs can still use. Linux keeps recently read
	 * files in the memory, and gives this memory back when a program needs it. The line
	 * {@code MemFree} does not count such memory, so it looks low on a computer that has plenty.
	 */
	private static final String AVAILABLE = "MemAvailable:";

	private final OperatingSystemMXBean system = getPlatformMXBean(OperatingSystemMXBean.class);

	/**
	 * Directory with the files of the Linux kernel.
	 */
	@ConfigProperty(name = "laptop.proc")
	Path proc;

	/**
	 * Returns the time since the computer started. The file holds two numbers, for example
	 * {@code 5025.28 38120.43}. The first one is the uptime in seconds.
	 *
	 * @return Uptime in whole seconds
	 */
	public long uptime() {

		final var file = proc.resolve("uptime");
		final var line = readFirstLine(file);
		final var seconds = substringBefore(line, ".");

		return Long.parseLong(seconds);
	}

	/**
	 * Returns the load of all processors. The JDK gives it as a fraction from 0 to 1, measured
	 * since the previous call.
	 *
	 * @return Load in whole percents, from 0 to 100
	 */
	public long load() {
		return round(100 * system.getCpuLoad());
	}

	/**
	 * Returns how much of the memory programs can still use.
	 *
	 * @return Free memory in whole percents, from 0 to 100
	 */
	public long freeMemory() {

		final var file = proc.resolve("meminfo");
		final var lines = readLines(file);
		final var total = findKilobytes(lines, TOTAL);
		final var available = findKilobytes(lines, AVAILABLE);

		return round(100.0 * available / total);
	}

	/**
	 * Finds one value in {@code /proc/meminfo}. Its lines look like {@code MemTotal: 15743796 kB}.
	 *
	 * @param lines the lines of the file
	 * @param label the start of the line with the value
	 * @return Value in kilobytes
	 */
	private static long findKilobytes(final List<String> lines, final String label) {

		final var line = lines
			.stream()
			.filter(candidate -> candidate.startsWith(label))
			.findFirst()
			.orElseThrow(() -> new IllegalStateException("No line %s in meminfo".formatted(label)));

		final var kilobytes = getDigits(line);

		return Long.parseLong(kilobytes);
	}
}
