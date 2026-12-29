package com.github.sarxos.ha.examples.solarhome.battery;

/**
 * Meter of the home battery.
 *
 * @see BatteryMeterSim
 */
public interface BatteryMeter {

	/**
	 * Measures how full the battery is.
	 *
	 * @return Charge in percent
	 */
	double charge();
}
