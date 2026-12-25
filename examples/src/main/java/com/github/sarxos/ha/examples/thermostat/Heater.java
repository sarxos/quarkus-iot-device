package com.github.sarxos.ha.examples.thermostat;

/**
 * State of the heater of the thermostat. The heater is either idle or heating, and the next state
 * depends only on the current state and on the temperature around the set point. It is a pure
 * function, so it is tested without Quarkus, devices or time.
 * <p>
 * The type is sealed, so the {@code switch} in {@link #next(double, double, double)} must handle
 * each state. A new state, for example a frost protection, does not compile until the switch
 * handles it.
 *
 * @author Bartosz Firyn (sarxos)
 */
public sealed interface Heater {

	/**
	 * The heater does not run.
	 */
	record Idle() implements Heater {}

	/**
	 * The heater runs.
	 */
	record Heating() implements Heater {}

	/**
	 * Decides the next state of the heater.
	 * <p>
	 * Below {@code setpoint - hysteresis} the heater starts, above {@code setpoint + hysteresis}
	 * it stops, and in between it keeps its current state. That dead band is the hysteresis. It
	 * stops the heater from switching on and off every few seconds around the set point.
	 *
	 * @param temperature measured temperature
	 * @param setpoint temperature to keep
	 * @param hysteresis allowed drift from the set point
	 * @return The next state, this state when nothing changes
	 */
	default Heater next(final double temperature, final double setpoint, final double hysteresis) {

		final var tooCold = temperature <= setpoint - hysteresis;
		final var tooWarm = temperature >= setpoint + hysteresis;

		return switch (this) {
			case Idle _ when tooCold -> new Heating();
			case Heating _ when tooWarm -> new Idle();
			case Idle idle -> idle;
			case Heating heating -> heating;
		};
	}
}
