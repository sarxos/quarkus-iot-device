package com.github.sarxos.ha.examples.solarhome.heater;

/**
 * Tank with water and an electric heater inside.
 *
 * @see BoilerSim
 */
public interface Boiler {

	/**
	 * Power that the heater takes when it is on, in watts.
	 */
	double POWER = 2000;

	/**
	 * Measures the water.
	 *
	 * @return Temperature in degrees Celsius
	 */
	double temperature();

	/**
	 * Switches the heater on.
	 */
	void switchOn();

	/**
	 * Switches the heater off.
	 */
	void switchOff();
}
