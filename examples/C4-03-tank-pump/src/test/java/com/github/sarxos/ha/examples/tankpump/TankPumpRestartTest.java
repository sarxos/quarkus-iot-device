package com.github.sarxos.ha.examples.tankpump;

import static com.github.sarxos.ha.examples.tankpump.TankPumpMeta.Entities.LEVEL;
import static com.github.sarxos.ha.examples.tankpump.TankPumpMeta.Entities.LOWER_LEVEL;
import static com.github.sarxos.ha.examples.tankpump.TankPumpMeta.Entities.MAX_PUMP_TIME;
import static com.github.sarxos.ha.examples.tankpump.TankPumpMeta.Entities.PUMP;
import static com.github.sarxos.ha.examples.tankpump.TankPumpMeta.Entities.PUMP_STATE;
import static com.github.sarxos.ha.examples.tankpump.TankPumpMeta.Entities.PUMP_TRIPPED;
import static com.github.sarxos.ha.examples.tankpump.TankPumpMeta.Entities.UPPER_LEVEL;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.testkit.DeviceProbe;
import com.github.sarxos.ha.testkit.RestartProfile;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;


/**
 * The pump tripped before the restart, so it stays tripped after it, and it still knows the time of
 * the failure.
 */
@QuarkusTest
@TestProfile(RestartProfile.class)
class TankPumpRestartTest {

	@Inject
	DeviceProbe<TankPump> probe;

	@Test
	void test_trippedPumpStaysTrippedAfterRestart() {

		probe
			.restore(UPPER_LEVEL, "80")
			.restore(LOWER_LEVEL, "20")
			.restore(MAX_PUMP_TIME, "10")
			.restore(PUMP_STATE, """
				{"state":"Tripped","attributes":{"at":"2026-12-24T18:00:00Z"}}""")
			.expect(PUMP_TRIPPED, true);

		// The tank is full, but a tripped pump does not start.

		probe
			.hold(LEVEL, 85.0)
			.tick()
			.expect(PUMP, false);

		final var at = Instant.parse("2026-12-24T18:00:00Z");
		final Pump state = probe.state();

		assertThat(state).isEqualTo(new Pump.Tripped(at));
	}
}
