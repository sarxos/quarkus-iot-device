package com.github.sarxos.ha.examples.thermostat;

import static com.github.sarxos.ha.examples.thermostat.ThermostatMeta.Entities.HEATING;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.Entity;

import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Decides the {@code heating} entity whenever an input of the thermostat changes.
 * <p>
 * This controller has no timer. It reacts only to {@link Changed} events - a new temperature
 * reading, a new set point from Home Assistant or the eco mode switch. Observers of
 * {@link Changed} run synchronously, inside the same lock as the change, so the decision always
 * sees a consistent set of values.
 *
 * @author Bartosz Firyn (sarxos)
 * @see Climate
 */
@Singleton
public class ThermostatController {

	/**
	 * The only entity this controller writes. Its changes are not inputs.
	 */
	private static final String OUTPUT = HEATING;

	@Inject
	Thermostat device;

	/**
	 * Receives changes of all entities of all devices, because it has no
	 * {@link Entity} qualifier, and keeps those that are inputs of this
	 * thermostat.
	 *
	 * @param change the change of any entity
	 */
	void onChanged(@Observes final Changed<?> change) {
		if (isInput(change)) {
			regulate();
		}
	}

	private void regulate() {

		final var temperature = device.temperature.get();

		// The temperature is unknown until the first reading, and deciding without it would only
		// guess.

		if (temperature == null) {
			return;
		}

		final var setpoint = setpoint();
		final var hysteresis = device.hysteresis.get();
		final var climate = new Climate(temperature, setpoint, hysteresis);
		final var heating = climate.heating(device.heating.get());

		device.heating.set(heating);
	}

	private double setpoint() {

		if (device.ecoMode.get()) {
			return device.ecoTemperature.get();
		}

		return device.comfortTemperature.get();
	}

	private static boolean isInput(final Changed<?> change) {

		if (!Thermostat.ID.equals(change.device())) {
			return false;
		}

		return !OUTPUT.equals(change.entity());
	}
}
