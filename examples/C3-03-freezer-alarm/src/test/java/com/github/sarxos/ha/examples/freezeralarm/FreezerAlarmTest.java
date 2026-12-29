package com.github.sarxos.ha.examples.freezeralarm;

import static com.github.sarxos.ha.examples.freezeralarm.FreezerAlarmMeta.Entities.ALARM;
import static com.github.sarxos.ha.examples.freezeralarm.FreezerAlarmMeta.Entities.FREE_MEMORY;
import static com.github.sarxos.ha.examples.freezeralarm.FreezerAlarmMeta.Entities.MAX_TEMPERATURE;
import static com.github.sarxos.ha.examples.freezeralarm.FreezerAlarmMeta.Entities.PROBE_FAILURE;
import static com.github.sarxos.ha.examples.freezeralarm.FreezerAlarmMeta.Entities.TEMPERATURE;
import static java.time.Duration.ofMinutes;
import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;


/**
 * The alarm has two causes, a warm freezer and a broken probe.
 */
@QuarkusTest
class FreezerAlarmTest {

	@Inject
	DeviceProbe<FreezerAlarm> probe;

	@Inject
	FreezerProbeSim freezer;

	@BeforeEach
	void reset() {
		freezer.setConnected(true);
		probe
			.accept(MAX_TEMPERATURE, "-15")
			.release(TEMPERATURE)
			.advance(ofSeconds(10))
			.expect(TEMPERATURE, -18)
			.expect(PROBE_FAILURE, false)
			.expect(ALARM, false);
	}

	@Test
	void test_raisesAlarmWhenTooWarm() {
		probe
			.hold(TEMPERATURE, -10.0)
			.expect(ALARM, true)
			.hold(TEMPERATURE, -16.0)
			.expect(ALARM, false);
	}

	@Test
	void test_raisesAlarmWhenProbeIsBroken() {

		freezer.setConnected(false);

		// The temperature still looks good, because the entity keeps the last reading.

		probe
			.advance(ofSeconds(10))
			.expect(TEMPERATURE, -18)
			.expect(PROBE_FAILURE, true)
			.expect(ALARM, true);

		freezer.setConnected(true);

		probe
			.advance(ofSeconds(10))
			.expect(ALARM, false);
	}

	@Test
	void test_alarmFollowsMaxTemperature() {
		probe
			.accept(MAX_TEMPERATURE, "-20")
			.expect(ALARM, true);
	}

	@Test
	void test_mixinAddsDiagnostics() {

		probe.advance(ofMinutes(1));

		final Long freeMemory = probe.get(FREE_MEMORY);

		assertThat(freeMemory).isPositive();
	}
}
