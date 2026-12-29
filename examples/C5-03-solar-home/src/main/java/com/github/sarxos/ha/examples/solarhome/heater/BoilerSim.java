package com.github.sarxos.ha.examples.solarhome.heater;

import static java.lang.Math.round;

import com.github.sarxos.ha.examples.solarhome.energy.SimulatedDay;
import com.github.sarxos.ha.examples.solarhome.energy.SimulatedDay.Stopwatch;

import io.quarkus.logging.Log;
import jakarta.annotation.Priority;
import jakarta.enterprise.inject.Reserve;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Tank that warms up when the heater is on, and cools down all the time, because somebody always
 * takes a shower. CDI uses this bean when the application has no other {@link Boiler}.
 */
@Singleton
@Reserve
@Priority(0)
public class BoilerSim implements Boiler {

	/**
	 * Temperature of the room, in degrees Celsius. The water never gets colder.
	 */
	private static final double ROOM = 20;

	/**
	 * How fast the heater warms the water, in degrees per hour.
	 */
	private static final double WARMING = 11;

	/**
	 * Part of the difference to the room that the water loses in an hour.
	 */
	private static final double COOLING = 0.04;

	@Inject
	SimulatedDay day;

	private Stopwatch stopwatch;

	private double temperature = 42.0;

	private volatile boolean on;

	@Override
	public double temperature() {

		if (stopwatch == null) {
			stopwatch = day.startStopwatch();
		}

		final var hours = stopwatch.lap();
		final var warming = on ? WARMING : 0;
		final var cooling = COOLING * (temperature - ROOM);

		temperature += (warming - cooling) * hours;

		return round(temperature * 10) / 10.0;
	}

	@Override
	public void switchOn() {
		on = true;
		Log.info("The heater is on");
	}

	@Override
	public void switchOff() {
		on = false;
		Log.info("The heater is off");
	}

	/**
	 * Indicates whether the heater works.
	 *
	 * @return True when the heater is on
	 */
	public boolean isOn() {
		return on;
	}
}
