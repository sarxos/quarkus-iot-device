package com.github.sarxos.ha.examples.barrelguardian;

/**
 * Source of liquid level measurements.
 */
public interface LevelSensor {

	/**
	 * Measures the liquid level.
	 *
	 * @return Liquid level in centimetres
	 */
	double read();
}
