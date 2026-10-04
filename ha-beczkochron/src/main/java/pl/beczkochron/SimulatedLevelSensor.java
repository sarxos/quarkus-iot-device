package pl.beczkochron;

import java.util.random.RandomGenerator;

import jakarta.annotation.Priority;
import jakarta.enterprise.inject.Reserve;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Simulated barrel: rain slowly fills it, the running pump drains it. Used until a real sensor, for
 * example HC-SR04, is available. Values change per read, that is per sampling tick.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
@Reserve
@Priority(0)
public class SimulatedLevelSensor implements LevelSensor {

	private static final double INFLOW = 0.4;
	private static final double DRAIN = 1.5;
	private static final double NOISE = 0.3;
	private static final double CAPACITY = 120.0;

	private final RandomGenerator random = RandomGenerator.getDefault();

	@Inject
	Beczkochron device;

	private double level = 50.0;

	@Override
	public double read() {

		// The nextDouble() is uniform in [0, 1), shifting it by 0.5 centres it on zero, so the
		// noise is a random value in [-NOISE / 2, NOISE / 2) that wobbles the level up and down
		// like a real sensor reading would, without drifting it in either direction on average.

		final var noise = (random.nextDouble() - 0.5) * NOISE;
		final var drain = isPumping() ? DRAIN : 0;

		level = Math.clamp(level + INFLOW + noise - drain, 0, CAPACITY);

		return Math.round(level * 10.0) / 10.0;
	}

	private boolean isPumping() {
		return Boolean.TRUE.equals(device.pump.get());
	}
}
