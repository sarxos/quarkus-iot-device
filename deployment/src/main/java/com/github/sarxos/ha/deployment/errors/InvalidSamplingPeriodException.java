package com.github.sarxos.ha.deployment.errors;

import org.jboss.jandex.MethodInfo;


/**
 * A sensor method declares {@code @Sampling} with an invalid {@code every}. Fields with
 * {@code @Sampling} are checked as sampling entities, see {@link SamplingEntityException}.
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
			Sensor method %s has @Sampling(every = "%s"), which is not a positive period. \
			Use a period such as 60s, 5m or PT1H.""".formatted(describe(method), every));
	}
}
