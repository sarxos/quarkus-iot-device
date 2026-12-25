package com.github.sarxos.ha.examples.pump;

/**
 * Hardware that measures the water level in the tank, for example an ultrasonic sensor above
 * the water.
 *
 * @author Bartosz Firyn (sarxos)
 * @see LevelSensorSim
 */
public interface LevelSensor {

	/**
	 * Measures the water level.
	 *
	 * @return Level in centimeters from the bottom of the tank
	 */
	double level();
}
