package com.github.sarxos.ha.examples.irrigation;

/**
 * Hardware that moves the water valves. A real implementation would drive two relays.
 *
 * @see ValvesSim
 */
public interface Valves {

	/**
	 * Opens the valve of a zone, so the water flows.
	 *
	 * @param zone the zone to water
	 */
	void open(Zone zone);

	/**
	 * Closes the valve of a zone.
	 *
	 * @param zone the zone to stop watering
	 */
	void close(Zone zone);
}
