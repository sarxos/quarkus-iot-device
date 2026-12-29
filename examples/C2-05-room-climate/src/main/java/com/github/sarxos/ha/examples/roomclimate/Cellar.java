package com.github.sarxos.ha.examples.roomclimate;

import com.github.sarxos.ha.api.HaDevice;

import jakarta.inject.Inject;


/**
 * The climate of a cellar. It has the same entities as {@link Bathroom}, because both implement
 * {@link RoomClimate}, but the values come from another probe.
 *
 * @see Bathroom
 */
@HaDevice(
	name = "Cellar",
	manufacturer = "sarxos",
	model = "RC-1")
public class Cellar implements RoomClimate {

	@Inject
	CellarProbeSim probe;

	/**
	 * Returns the probe that hangs in the cellar.
	 *
	 * @return Probe of the cellar
	 */
	@Override
	public ClimateProbe climateProbe() {
		return probe;
	}
}
