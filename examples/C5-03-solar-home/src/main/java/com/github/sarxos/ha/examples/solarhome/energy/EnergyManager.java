package com.github.sarxos.ha.examples.solarhome.energy;

import static java.lang.Math.max;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import com.github.sarxos.ha.examples.solarhome.battery.HomeBattery;
import com.github.sarxos.ha.examples.solarhome.heater.WaterHeater;
import com.github.sarxos.ha.examples.solarhome.panels.SolarPanels;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Decides who gets the solar energy. First the house, then the battery, and the rest is for the
 * water heater. It is the only class that knows all three devices. They do not know each other.
 * <p>
 * It is a normal bean with no state of its own. It reads the devices and computes. The water
 * heater reads the result like a value from any other hardware, with {@code Source.of(...)}.
 */
@Singleton
public class EnergyManager {

	private static final double NOTHING = 0;

	@Inject
	SolarPanels panels;

	@Inject
	HomeBattery battery;

	@Inject
	WaterHeater heater;

	@ConfigProperty(name = "solar-home.base-load")
	double baseLoad;

	/**
	 * Computes the solar power that nobody needs. The power of the heater does not count here,
	 * because the heater asks how much it could take. Otherwise it would switch off right after it
	 * switched on.
	 *
	 * @return Free power in watts, zero when the battery still needs energy for the night
	 */
	public double surplus() {

		final var isReadyForNight = battery.isReadyForNight();

		if (!isReadyForNight) {
			return NOTHING;
		}

		final var left = panels.currentPower() - baseLoad;

		return max(NOTHING, left);
	}

	/**
	 * Computes the power that goes to the battery.
	 *
	 * @return Power in watts, negative when the battery feeds the house
	 */
	public double batteryPower() {
		return panels.currentPower() - baseLoad - heater.currentPower();
	}
}
