package com.github.sarxos.ha.examples.laptop;

import static com.github.sarxos.ha.examples.laptop.LaptopMeta.Entities.BATTERY_CHARGING;
import static com.github.sarxos.ha.examples.laptop.LaptopMeta.Entities.BATTERY_LEVEL;
import static com.github.sarxos.ha.examples.laptop.LaptopMeta.Entities.BATTERY_LOW;
import static com.github.sarxos.ha.examples.laptop.LaptopMeta.Entities.FREE_MEMORY;
import static com.github.sarxos.ha.examples.laptop.LaptopMeta.Entities.LOAD;
import static com.github.sarxos.ha.examples.laptop.LaptopMeta.Entities.UPTIME;
import static java.nio.file.Files.createDirectories;
import static java.nio.file.Files.writeString;
import static java.time.Duration.ofMinutes;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Path;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;


/**
 * The test writes the files that Linux writes on a real laptop, and checks what the entities make
 * of them. Only the load comes from the real computer. One minute is the longest period of the
 * device, so after a minute every entity has a new value.
 */
@QuarkusTest
class LaptopTest {

	@ConfigProperty(name = "laptop.battery")
	Path battery;

	@ConfigProperty(name = "laptop.proc")
	Path proc;

	@Inject
	DeviceProbe<Laptop> probe;

	/**
	 * Writes the files of a laptop that runs on a battery which is neither low nor charging.
	 *
	 * @throws IOException when a file cannot be written
	 */
	@BeforeEach
	void writeFiles() throws IOException {

		createDirectories(battery);
		createDirectories(proc);

		writeBattery("73", "Discharging");
		writeString(proc.resolve("uptime"), "5025.28 38120.43\n");
		writeString(proc.resolve("meminfo"), """
			MemTotal:       16000000 kB
			MemFree:         1000000 kB
			MemAvailable:    6000000 kB
			""");
	}

	@ParameterizedTest
	@CsvSource({
		"100, Full, true, false",
		"73, Discharging, false, false",
		"73, Charging, true, false",
		"80, Not charging, true, false",
		"100, Discharging, false, false",
		"21, Discharging, false, false",
		"20, Discharging, false, true",
		"5, Charging, true, true"
	})
	void test_readsBattery(
		final int level,
		final String status,
		final boolean isCharging,
		final boolean isLow) throws IOException {

		writeBattery(String.valueOf(level), status);

		probe
			.advance(ofMinutes(1))
			.expect(BATTERY_LEVEL, level)
			.expect(BATTERY_CHARGING, isCharging)
			.expect(BATTERY_LOW, isLow);
	}

	@Test
	void test_readsUptimeInWholeSeconds() {
		probe
			.advance(ofMinutes(1))
			.expect(UPTIME, 5025L);
	}

	@Test
	void test_readsFreeMemoryWithFileCache() {

		// 6 of 16 GB is 37.5 percent. The free memory without the file cache would give 6.

		probe
			.advance(ofMinutes(1))
			.expect(FREE_MEMORY, 38L);
	}

	@Test
	void test_readsLoadInPercent() {

		probe.advance(ofMinutes(1));

		final Long load = probe.get(LOAD);

		assertThat(load).isBetween(0L, 100L);
	}

	/**
	 * Writes the files of the battery, each with a new line at the end, as Linux does.
	 *
	 * @param level the level in percent
	 * @param status the status, for example {@code Charging}
	 * @throws IOException when a file cannot be written
	 */
	private void writeBattery(final String level, final String status) throws IOException {
		writeString(battery.resolve("capacity"), level + "\n");
		writeString(battery.resolve("status"), status + "\n");
	}
}
