package com.github.sarxos.ha.examples.washingmachine;

/**
 * Meter between the wall socket and the washing machine.
 *
 * @see PowerMeterSim
 */
public interface PowerMeter {

	/**
	 * Measures the power that the machine takes now.
	 *
	 * @return Power in watts
	 */
	double power();
}
