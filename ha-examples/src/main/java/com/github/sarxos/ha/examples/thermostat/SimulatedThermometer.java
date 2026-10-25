package com.github.sarxos.ha.examples.thermostat;

import jakarta.annotation.Priority;
import jakarta.enterprise.inject.Reserve;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Simulated room: it cools down towards the outside temperature and warms up while the heater runs.
 * Values change per read, that is per sampling tick. It is a reserve bean, so a real
 * {@link Thermometer} bean replaces it.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
@Reserve
@Priority(0)
public class SimulatedThermometer implements Thermometer {

	private static final double OUTSIDE = 10.0;
	private static final double HEAT_LOSS = 0.01;
	private static final double HEATER_GAIN = 0.2;

	@Inject
	Thermostat device;

	private double temperature = 19.0;

	@Override
	public double read() {

		// The room loses a small fraction of its difference to the outside on every read, so it
		// cools quickly when warm and slowly when it is close to the outside temperature.

		final var loss = (temperature - OUTSIDE) * HEAT_LOSS;
		final var gain = isHeating() ? HEATER_GAIN : 0;

		temperature = temperature - loss + gain;

		return Math.round(temperature * 10.0) / 10.0;
	}

	private boolean isHeating() {
		return Boolean.TRUE.equals(device.heating.get());
	}
}
