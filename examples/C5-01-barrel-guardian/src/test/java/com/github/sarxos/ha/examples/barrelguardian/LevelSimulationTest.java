package com.github.sarxos.ha.examples.barrelguardian;

import static com.github.sarxos.ha.examples.barrelguardian.BarrelGuardianMeta.Entities.LIQUID_LEVEL;
import static com.github.sarxos.ha.examples.barrelguardian.BarrelGuardianMeta.Entities.LOWER_LEVEL;
import static com.github.sarxos.ha.examples.barrelguardian.BarrelGuardianMeta.Entities.MAX_PUMP_TIME;
import static com.github.sarxos.ha.examples.barrelguardian.BarrelGuardianMeta.Entities.PUMP;
import static com.github.sarxos.ha.examples.barrelguardian.BarrelGuardianMeta.Entities.UPPER_LEVEL;
import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;


/**
 * The web page sets the level by hand: it overrides the level sensor and releases the override at
 * once. The simulated barrel takes the new level, so the simulation goes on from there.
 */
@QuarkusTest
class LevelSimulationTest {

	/**
	 * Level between the thresholds, so the pump logic does not switch the pump.
	 */
	private static final double MIDDLE = 50.0;

	/**
	 * Largest difference of a reading from the level of the barrel: half of the noise, rounded.
	 */
	private static final double ONE_READING = 0.2;

	@Inject
	DeviceProbe<BarrelGuardian> probe;

	@BeforeEach
	void reset() {
		probe
			.accept(UPPER_LEVEL, "80")
			.accept(LOWER_LEVEL, "20")
			.accept(MAX_PUMP_TIME, "300")
			.accept(PUMP, "OFF");
	}

	@AfterEach
	void stopPump() {
		probe.accept(PUMP, "OFF");
	}

	@Test
	void test_levelSetByHandMovesSimulatedBarrel() {

		probe
			.accept(LIQUID_LEVEL, "50")
			.accept(LIQUID_LEVEL, "");

		final Double level = probe.get(LIQUID_LEVEL);

		assertThat(level).isCloseTo(MIDDLE, within(ONE_READING));
	}

	@Test
	void test_pumpDrainsFromLevelSetByHand() {

		probe
			.accept(LIQUID_LEVEL, "50")
			.accept(LIQUID_LEVEL, "");

		final Double before = probe.get(LIQUID_LEVEL);

		probe
			.accept(PUMP, "ON")
			.advance(ofSeconds(3));

		final Double after = probe.get(LIQUID_LEVEL);

		assertThat(after).isLessThan(before);
	}
}
