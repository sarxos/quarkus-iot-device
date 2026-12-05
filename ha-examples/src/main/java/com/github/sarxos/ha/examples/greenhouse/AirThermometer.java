package com.github.sarxos.ha.examples.greenhouse;

/**
 * Hardware that measures the air temperature in the greenhouse, for example a DS18B20 on a 1-Wire
 * bus.
 *
 * @author Bartosz Firyn (sarxos)
 * @see AirThermometerSim
 */
public interface AirThermometer {

	/**
	 * Measures the temperature.
	 *
	 * @return Temperature in degrees Celsius
	 */
	double read();
}
