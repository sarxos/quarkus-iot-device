package com.github.sarxos.ha.examples.diagnostics;

import static com.github.sarxos.ha.examples.diagnostics.SmartPlugMeta.Entities.FREE_MEMORY;
import static com.github.sarxos.ha.examples.diagnostics.SmartPlugMeta.Entities.POWER;
import static com.github.sarxos.ha.examples.diagnostics.SmartPlugMeta.Entities.UPTIME;
import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.api.Diagnostics;
import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;


/**
 * Checks that the device has the sensors from {@link Diagnostics} next to its own switch.
 */
@QuarkusTest
class SmartPlugTest {

	/**
	 * Value that a reading never gives, because neither the uptime nor the memory is negative.
	 */
	private static final long STALE = -1;

	@Inject
	DeviceProbe<SmartPlug> probe;

	/**
	 * Both values come from the running JVM, so the test does not know them exactly. It marks them
	 * as stale and checks that the framework reads them again within a minute.
	 */
	@Test
	void test_readsDiagnosticsEveryMinute() {

		probe
			.set(UPTIME, STALE)
			.set(FREE_MEMORY, STALE)
			.advance(ofSeconds(60));

		final Long uptime = probe.get(UPTIME);
		final Long freeMemory = probe.get(FREE_MEMORY);

		assertThat(uptime).isNotNegative();
		assertThat(freeMemory).isNotNegative();
	}

	@Test
	void test_followsCommands() {
		probe
			.accept(POWER, "ON")
			.expect(POWER, true)
			.accept(POWER, "OFF")
			.expect(POWER, false);
	}
}
