package pl.beczkochron;

import java.util.random.RandomGenerator;


/**
 * Random walk of the level between 0 and 100 cm, same as _simulate_level() in python. To be
 * replaced by HC-SR04.
 *
 * @author Bartosz Firyn (sarxos)
 */
public class LevelSensorSim implements LevelSensor {

	private final RandomGenerator random = RandomGenerator.getDefault();

	private double level = 50.0;
	private int direction = 1;

	@Override
	public double read() {

		final var delta = (random.nextDouble() - 0.5) * 1.0;

		level += delta + direction * 0.3;

		if (level >= 100.0) {
			direction = -1;
		} else if (level <= 0.0) {
			direction = 1;
		}

		level = Math.clamp(level, 0.0, 100.0);

		return Math.round(level * 10.0) / 10.0;
	}
}
