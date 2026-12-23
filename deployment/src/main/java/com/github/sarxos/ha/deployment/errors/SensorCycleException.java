package com.github.sarxos.ha.deployment.errors;

import org.jboss.jandex.MethodInfo;


/**
 * Error thrown when two sensor methods, computed or sampling, call each other, directly or through
 * other methods. A call of a sensor method returns the value of its entity, so the sensors read
 * each other. Each new value of one computes the other again, and the values can change without
 * end. A sensor method that calls only itself is no error, it gets its previous value.
 * <p>
 * To fix it, remove the call that closes the cycle.
 *
 * @author Bartosz Firyn (sarxos)
 */
@SuppressWarnings("serial")
public final class SensorCycleException extends ModelException {

	/**
	 * Creates the exception.
	 *
	 * @param message full sentences saying what is wrong, where, and what to change
	 */
	private SensorCycleException(final String message) {
		super(message);
	}

	/**
	 * Creates the exception.
	 *
	 * @param sensor the first sensor method in the cycle
	 * @param cycle the chain of calls, one indented line per step like in a stack trace
	 * @return New exception
	 */
	public static SensorCycleException of(final MethodInfo sensor, final String cycle) {

		final var method = describe(sensor);
		final var message = """
			Sensor method %s reads itself through other sensor methods:
			%s
			A call of a sensor method returns the value of its sensor, so each new value \
			of one sensor computes the other again, and the values can change without end. \
			Remove the call that closes the cycle.""".formatted(method, cycle);

		return new SensorCycleException(message);
	}
}
