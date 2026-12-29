package com.github.sarxos.ha.examples.solarhome.battery;

import static com.github.sarxos.ha.api.NumericMode.SLIDER;
import static com.github.sarxos.ha.api.SensorDeviceClass.BATTERY;
import static com.github.sarxos.ha.api.StateClass.MEASUREMENT;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.Source;
import com.github.sarxos.ha.api.State;


/**
 * Battery that keeps the energy for the night. It charges first, and only then the water heater may
 * take the energy that is left.
 */
@HaDevice(
	name = "Home Battery",
	manufacturer = "sarxos",
	model = "SH-BAT")
public class HomeBattery {

	/**
	 * How full the battery is.
	 */
	@Sampling(every = "5s")
	@Sensor(
		name = "Charge",
		unit = "%",
		deviceClass = BATTERY,
		stateClass = MEASUREMENT)
	State<Double> charge = Source.of(BatteryMeter::charge);

	/**
	 * Charge that the house needs for the night. Below it, nobody else gets the solar energy.
	 */
	@Numeric(
		name = "Night reserve",
		unit = "%",
		min = 0,
		max = 100,
		step = 5,
		initial = 60,
		mode = SLIDER,
		icon = "mdi:weather-night")
	State<Double> nightReserve;

	/**
	 * Checks whether the battery has enough energy for the night.
	 *
	 * @return True when the charge is known and reaches the reserve
	 */
	public boolean isReadyForNight() {
		final var current = charge.get();
		return current != null && current >= nightReserve.get();
	}
}
