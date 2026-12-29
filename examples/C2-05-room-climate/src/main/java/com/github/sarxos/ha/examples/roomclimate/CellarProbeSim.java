package com.github.sarxos.ha.examples.roomclimate;

import jakarta.inject.Singleton;


/**
 * Simulated probe in a cellar, where the air is always cold and humid.
 */
@Singleton
public class CellarProbeSim implements ClimateProbe {

	/**
	 * Temperature of the cellar.
	 */
	static final double TEMPERATURE = 12.0;

	/**
	 * Humidity of the cellar.
	 */
	static final double HUMIDITY = 80.0;

	/**
	 * Returns the simulated temperature.
	 *
	 * @return Temperature in degrees Celsius
	 */
	@Override
	public double temperature() {
		return TEMPERATURE;
	}

	/**
	 * Returns the simulated humidity.
	 *
	 * @return Humidity in percent
	 */
	@Override
	public double humidity() {
		return HUMIDITY;
	}
}
