package pl.beczkochron;

import java.util.function.BooleanSupplier;
import java.util.random.RandomGenerator;


/**
 * Simulated barrel. Rain slowly fills it, the running pump drains it. To be replaced by HC-SR04.
 *
 * @author Bartosz Firyn (sarxos)
 */
public class LevelSensorSim implements LevelSensor {

	private static final double INFLOW = 0.4;
	private static final double DRAIN = 1.5;
	private static final double NOISE = 0.3;
	private static final double CAPACITY = 120.0;

	private final RandomGenerator random = RandomGenerator.getDefault();

	private BooleanSupplier pumping = () -> false;
	private double level = 50.0;

	public void pumping(final BooleanSupplier pumping) {
		this.pumping = pumping;
	}

	@Override
	public double read() {

		final var noise = (random.nextDouble() - 0.5) * NOISE;
		final var drain = pumping.getAsBoolean() ? DRAIN : 0;

		level = Math.clamp(level + INFLOW + noise - drain, 0, CAPACITY);

		return Math.round(level * 10.0) / 10.0;
	}
}
