package com.github.sarxos.ha.examples.solarhome.panels;

/**
 * Inverter of the solar panels. It knows how much power they give.
 *
 * @see InverterSim
 */
public interface Inverter {

	/**
	 * Measures the power of the panels.
	 *
	 * @return Power in watts, zero at night
	 */
	double power();
}
