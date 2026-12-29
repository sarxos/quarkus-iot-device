package com.github.sarxos.ha.examples.roomclimate;

/**
 * Hardware that measures the air in a room, for example a DHT22 or a BME280.
 *
 * @see BathroomProbeSim
 * @see CellarProbeSim
 */
public interface ClimateProbe {

	/**
	 * Measures the temperature of the air.
	 *
	 * @return Temperature in degrees Celsius
	 */
	double temperature();

	/**
	 * Measures the relative humidity of the air.
	 *
	 * @return Humidity in percent, from 0 to 100
	 */
	double humidity();
}
