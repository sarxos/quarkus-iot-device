package com.github.sarxos.ha.examples.thermostat;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.Tick;

import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Reads the thermometer on every tick and stores the reading in the {@code temperature} entity.
 * Storing it fires a {@link Changed} event when the value differs, which
 * wakes up {@link ThermostatController}.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
public class TemperatureSampler {

	@Inject
	Thermostat device;

	@Inject
	Thermometer thermometer;

	void sample(@Observes final Tick tick) {

		final var temperature = thermometer.read();

		device.temperature.set(temperature);
	}
}
