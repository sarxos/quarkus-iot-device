package com.github.sarxos.ha.examples.laptop;

import static com.github.sarxos.ha.examples.laptop.SystemFilesUtils.readFirstLine;

import java.nio.file.Path;
import java.util.Set;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import jakarta.inject.Singleton;


/**
 * Battery of the laptop. Linux gives its state as small text files in one directory, for example
 * {@code /sys/class/power_supply/BAT0}. Each file holds one value, and Linux writes a fresh value
 * at every read.
 */
@Singleton
public class Battery {

	/**
	 * The highest level, in percent, at which the battery is low.
	 */
	private static final int LOW_LEVEL = 20;

	/**
	 * Values of the {@code status} file when the laptop is plugged in. Linux writes {@code Full}
	 * when the battery needs no more charge, and {@code Not charging} when the laptop holds the
	 * battery below 100 percent to make it last longer. Without the cable, the status is
	 * {@code Discharging}.
	 */
	private static final Set<String> PLUGGED_IN_STATUSES = Set.of("Charging", "Full", "Not charging");

	/**
	 * Directory with the files of the battery.
	 */
	@ConfigProperty(name = "laptop.battery")
	Path directory;

	/**
	 * Returns the charge left in the battery.
	 *
	 * @return Level in percent, from 0 to 100
	 */
	public int level() {

		final var capacity = directory.resolve("capacity");
		final var level = readFirstLine(capacity);

		return Integer.parseInt(level);
	}

	/**
	 * Checks whether the laptop is plugged in, also when the battery is full and takes no more
	 * charge.
	 *
	 * @return True when the laptop is plugged in
	 */
	public boolean isPluggedIn() {

		final var file = directory.resolve("status");
		final var status = readFirstLine(file);

		return PLUGGED_IN_STATUSES.contains(status);
	}

	/**
	 * Checks whether the battery is low, also when it is already charging.
	 *
	 * @return True when the level is 20 percent or less
	 */
	public boolean isLow() {
		return level() <= LOW_LEVEL;
	}
}
