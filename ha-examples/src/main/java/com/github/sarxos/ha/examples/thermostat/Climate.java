package com.github.sarxos.ha.examples.thermostat;

/**
 * Everything the thermostat needs to decide, captured at one moment. Deciding is a pure function
 * of these values, so it is tested without Quarkus, devices or time.
 *
 * @author Bartosz Firyn (sarxos)
 * @param temperature measured temperature
 * @param setpoint temperature to keep
 * @param hysteresis allowed drift from the set point
 */
public record Climate(double temperature, double setpoint, double hysteresis) {

	/**
	 * Decides whether the heater should run.
	 * <p>
	 * Below {@code setpoint - hysteresis} the heater starts, above {@code setpoint + hysteresis}
	 * it stops, and in between it keeps doing what it does. That dead band is the hysteresis.
	 *
	 * @param heating whether the heater runs now
	 * @return True when the heater should run
	 */
	public boolean heating(final boolean heating) {

		if (isTooCold()) {
			return true;
		}
		if (isTooWarm()) {
			return false;
		}

		return heating;
	}

	private boolean isTooCold() {
		return temperature <= setpoint - hysteresis;
	}

	private boolean isTooWarm() {
		return temperature >= setpoint + hysteresis;
	}
}
