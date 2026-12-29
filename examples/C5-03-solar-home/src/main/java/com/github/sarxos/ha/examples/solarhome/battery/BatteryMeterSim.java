package com.github.sarxos.ha.examples.solarhome.battery;

import static java.lang.Math.clamp;
import static java.lang.Math.round;

import com.github.sarxos.ha.examples.solarhome.energy.EnergyManager;
import com.github.sarxos.ha.examples.solarhome.energy.SimulatedDay;
import com.github.sarxos.ha.examples.solarhome.energy.SimulatedDay.Stopwatch;

import jakarta.annotation.Priority;
import jakarta.enterprise.inject.Reserve;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Battery that charges from the panels and feeds the house at night. CDI uses this bean when the
 * application has no other {@link BatteryMeter}.
 */
@Singleton
@Reserve
@Priority(0)
public class BatteryMeterSim implements BatteryMeter {

	/**
	 * Energy in a full battery, in watt-hours.
	 */
	private static final double CAPACITY = 10_000;

	@Inject
	EnergyManager energy;

	@Inject
	SimulatedDay day;

	private Stopwatch stopwatch;

	private double charge = 50.0;

	@Override
	public double charge() {

		if (stopwatch == null) {
			stopwatch = day.startStopwatch();
		}

		// The power is positive when the battery charges and negative when it feeds the house.

		final var power = energy.batteryPower();
		final var hours = stopwatch.lap();
		final var change = 100 * power * hours / CAPACITY;

		charge = clamp(charge + change, 0, 100);

		return round(charge * 10) / 10.0;
	}
}
