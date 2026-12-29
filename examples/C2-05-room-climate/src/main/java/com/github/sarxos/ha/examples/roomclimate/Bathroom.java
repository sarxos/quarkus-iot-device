package com.github.sarxos.ha.examples.roomclimate;

import com.github.sarxos.ha.api.HaDevice;

import jakarta.inject.Inject;


/**
 * The climate of a bathroom. All entities come from {@link RoomClimate}, the class only says which
 * probe measures the room.
 *
 * @see Cellar
 */
@HaDevice(
	name = "Bathroom",
	manufacturer = "sarxos",
	model = "RC-1")
public class Bathroom implements RoomClimate {

	@Inject
	BathroomProbeSim probe;

	/**
	 * Returns the probe that hangs in the bathroom.
	 *
	 * @return Probe of the bathroom
	 */
	@Override
	public ClimateProbe climateProbe() {
		return probe;
	}
}
