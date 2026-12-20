package com.github.sarxos.ha.deployment.errors;

import org.jboss.jandex.MethodInfo;


/**
 * A sensor method declares an invalid {@code every}. A method without {@code every} is valid, it
 * is a computed sensor. Fields with {@code every} are checked as sampling entities.
 *
 * @author Bartosz Firyn (sarxos)
 */
@SuppressWarnings("serial")
public final class InvalidSamplingPeriodException extends ModelException {

	private InvalidSamplingPeriodException(final String message) {
		super(message);
	}

	/**
	 * Creates the exception for an {@code every} that is not a positive period.
	 *
	 * @param method the sensor method
	 * @param every the declared period
	 * @return New exception
	 */
	public static InvalidSamplingPeriodException invalid(final MethodInfo method, final String every) {
		return new InvalidSamplingPeriodException("""
			Sensor method %s has every = "%s", which is not a positive period. \
			Use a period such as 60s, 5m or PT1H.""".formatted(describe(method), every));
	}
}
