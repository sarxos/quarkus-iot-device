package com.github.sarxos.ha.deployment.errors;

import org.jboss.jandex.MethodInfo;


/**
 * Error thrown when a sensor method, computed or sampling, calls itself, directly or through other
 * methods. This is bad, because a sensor method has no parameters. Each call starts with the same
 * arguments, so the calls stop only when a field or the hardware changes. When they do not change,
 * the calls never end and the stack overflows.
 * <p>
 * To fix it, remove the call that closes the cycle. To retry a read, use a loop with a limit.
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
	 * @param sensor the sensor method in the cycle
	 * @param cycle the chain of calls, one indented line per step like in a stack trace
	 * @return New exception
	 */
	public static SensorCycleException of(final MethodInfo sensor, final String cycle) {

		final var method = describe(sensor);
		final var message = """
			Sensor method %s calls itself:
			%s
			The method has no parameters, so the calls \
			stop only when a field or the hardware changes, and the stack can overflow. \
			Remove the call that closes the cycle. To retry a read, use a loop with \
			a limit.""".formatted(method, cycle);

		return new SensorCycleException(message);
	}
}
