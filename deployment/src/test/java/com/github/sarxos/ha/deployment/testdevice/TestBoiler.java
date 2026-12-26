package com.github.sarxos.ha.deployment.testdevice;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.State;

import jakarta.validation.constraints.AssertTrue;


/**
 * A boiler for the restore tests. It has two set points and one rule that joins them - the eco
 * temperature must be lower than the comfort temperature. Thus one set point alone can break the
 * rule that both together keep.
 */
@HaDevice(
	id = "boiler",
	name = "Boiler")
public class TestBoiler {

	/**
	 * Device identifier.
	 */
	public static final String ID = "boiler";

	/**
	 * Identifier of the comfort temperature entity.
	 */
	public static final String COMFORT = "comfort_temperature";

	/**
	 * Identifier of the eco temperature entity.
	 */
	public static final String ECO = "eco_temperature";

	/**
	 * Temperature when somebody is at home. Starts at 21.
	 */
	@Numeric(
		name = "Comfort temperature",
		min = 5,
		max = 30,
		initial = 21)
	State<Double> comfortTemperature;

	/**
	 * Temperature when nobody is at home. Starts at 17.
	 */
	@Numeric(
		name = "Eco temperature",
		min = 5,
		max = 30,
		initial = 17)
	State<Double> ecoTemperature;

	/**
	 * Checks whether the eco temperature is lower than the comfort temperature.
	 *
	 * @return True when the set points are in order
	 */
	@AssertTrue(message = "Eco temperature must be lower than comfort temperature.")
	boolean isEcoBelowComfort() {
		return ecoTemperature.get() < comfortTemperature.get();
	}
}
