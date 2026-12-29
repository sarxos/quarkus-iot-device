package com.github.sarxos.ha.examples.barrelguardian;

import static com.github.sarxos.ha.examples.barrelguardian.BarrelGuardianMeta.Entities.LIQUID_LEVEL;

import java.time.Duration;
import java.time.Instant;
import java.util.random.RandomGenerator;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.Entity;
import com.github.sarxos.ha.api.TimeService;

import jakarta.annotation.Priority;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.inject.Reserve;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Simulated barrel. Rain slowly fills it, the running pump drains it. Used until a real sensor, for
 * example HC-SR04, is available. The level changes with the time between two readings, and the
 * noise is only on the reading. So an extra reading, for example at the release of an override,
 * does not move the barrel.
 * <p>
 * The ticker thread reads the sensor, and the thread of a command sets the level by hand, so both
 * methods are synchronized.
 * <p>
 * A level set by hand, for example from the web page, moves the simulated barrel to that level,
 * and the simulation goes on from there. So the pump drains the water from the new level.
 */
@Singleton
@Reserve
@Priority(0)
public class LevelSensorSim implements LevelSensor {

	/**
	 * Rain inflow in centimetres per second.
	 */
	private static final double INFLOW = 0.4;

	/**
	 * Drain of the running pump in centimetres per second.
	 */
	private static final double DRAIN = 1.5;

	/**
	 * Width of the noise on a reading, in centimetres.
	 */
	private static final double NOISE = 0.3;

	/**
	 * Height of the barrel in centimetres.
	 */
	private static final double CAPACITY = 120.0;

	/**
	 * Milliseconds in one second.
	 */
	private static final double MILLIS_IN_SECOND = 1000.0;

	/**
	 * Source of the noise on a reading.
	 */
	private final RandomGenerator random = RandomGenerator.getDefault();

	/**
	 * The device, to see whether the pump runs.
	 */
	@Inject
	BarrelGuardian device;

	/**
	 * Source of time, controlled in tests.
	 */
	@Inject
	TimeService time;

	/**
	 * Level of the simulated barrel in centimetres, without the noise.
	 */
	private double level = 50.0;

	/**
	 * Time of the last reading or of the last level set by hand, null before the first reading.
	 */
	private Instant movedAt;

	/**
	 * The last reading with its noise and rounding, NaN before the first reading.
	 */
	private double lastReading = Double.NaN;

	@Override
	public synchronized double read() {

		final var now = time.now();
		final var seconds = secondsSinceMove(now);
		final var drain = isPumping() ? DRAIN : 0;

		level = Math.clamp(level + (INFLOW - drain) * seconds, 0, CAPACITY);
		movedAt = now;

		// The nextDouble() is uniform in [0, 1), shifting it by 0.5 centres it on zero, so the
		// noise is a random value in [-NOISE / 2, NOISE / 2) that wobbles the reading up and down
		// like a real sensor would. The noise is not added to the level, so readings do not drift.

		final var noise = (random.nextDouble() - 0.5) * NOISE;
		final var reading = Math.clamp(level + noise, 0, CAPACITY);

		lastReading = Math.round(reading * 10.0) / 10.0;

		return lastReading;
	}

	/**
	 * Returns the time since the barrel moved last, in seconds. Before the first reading the
	 * barrel has not moved yet, so the time is zero. Time that goes back, for example controlled
	 * time in a test, also gives zero, so the barrel never moves against the pump.
	 *
	 * @param now the current time
	 * @return Seconds since the last reading or the last level set by hand
	 */
	private double secondsSinceMove(final Instant now) {

		if (movedAt == null) {
			return 0;
		}

		final var elapsed = Duration.between(movedAt, now);
		final var seconds = elapsed.toMillis() / MILLIS_IN_SECOND;

		return Math.max(0, seconds);
	}

	/**
	 * Moves the simulated barrel to a level set by hand. The web page overrides the level sensor
	 * and releases the override at once, so the next readings come from the new level. With the
	 * sensor locked on the page, the override stays: the barrel still moves, but the application
	 * sees the held level until the release. Readings of the sensor are internal changes and do
	 * not move the barrel. A release is an external change too, but its new value is the fresh
	 * reading of this simulator, so the barrel does not take the noise of that reading. A level
	 * restored at start moves the barrel, because it is not a reading of this simulator.
	 *
	 * @param change the change of the liquid level
	 */
	synchronized void onLevelSetByHand(@Observes @Entity(LIQUID_LEVEL) final Changed<Double> change) {

		final var byHand = change.external();
		final var newLevel = change.newValue();

		if (!byHand || newLevel == null || isLastReading(newLevel)) {
			return;
		}

		level = newLevel;
		movedAt = time.now();
	}

	/**
	 * Indicates whether a value is the last reading of this simulator, that is the fresh reading at
	 * the release of an override.
	 *
	 * @param value the new value of the liquid level
	 * @return True when the value is the last reading
	 */
	private boolean isLastReading(final double value) {
		return Double.compare(value, lastReading) == 0;
	}

	/**
	 * Indicates whether the pump drains the barrel now.
	 *
	 * @return True when the pump is on
	 */
	private boolean isPumping() {
		return Boolean.TRUE.equals(device.pump.get());
	}
}
