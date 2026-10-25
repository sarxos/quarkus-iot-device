package com.github.sarxos.ha.examples.thermostat;

/**
 * Hardware that measures the room temperature, for example a DS18B20 on a 1-Wire bus.
 *
 * @author Bartosz Firyn (sarxos)
 * @see SimulatedThermometer
 */
public interface Thermometer {

	/**
	 * Measures the temperature.
	 *
	 * @return Temperature in degrees Celsius
	 */
	double read();
}
