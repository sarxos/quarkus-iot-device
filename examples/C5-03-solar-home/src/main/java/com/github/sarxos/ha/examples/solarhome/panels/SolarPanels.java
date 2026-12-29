package com.github.sarxos.ha.examples.solarhome.panels;

import static com.github.sarxos.ha.api.SensorDeviceClass.POWER;
import static com.github.sarxos.ha.api.StateClass.MEASUREMENT;
import static org.apache.commons.lang3.ObjectUtils.getIfNull;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.Source;
import com.github.sarxos.ha.api.State;


/**
 * Solar panels on the roof. This device only shows how much power they give. It does not know who
 * uses the power.
 */
@HaDevice(
	name = "Solar Panels",
	manufacturer = "sarxos",
	model = "SH-PV")
public class SolarPanels {

	private static final double NO_POWER = 0.0;

	/**
	 * Power that the panels give now.
	 */
	@Sampling(every = "5s")
	@Sensor(
		name = "Power",
		unit = "W",
		deviceClass = POWER,
		stateClass = MEASUREMENT)
	State<Double> power = Source.of(Inverter::power);

	/**
	 * Returns the power for the other parts of the application.
	 *
	 * @return Power in watts, zero before the first reading
	 */
	public double currentPower() {
		return getIfNull(power.get(), NO_POWER);
	}
}
