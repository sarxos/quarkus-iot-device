package com.github.sarxos.ha.examples.freezeralarm;

/**
 * Temperature probe inside the freezer, on a cable that somebody can pull out.
 *
 * @see FreezerProbeSim
 */
public interface FreezerProbe {

	/**
	 * Measures the temperature.
	 *
	 * @return Temperature in degrees Celsius
	 * @throws IllegalStateException when the probe is not connected
	 */
	double temperature();

	/**
	 * Indicates whether the probe answers.
	 *
	 * @return True when the probe can measure the temperature
	 */
	boolean isConnected();
}
