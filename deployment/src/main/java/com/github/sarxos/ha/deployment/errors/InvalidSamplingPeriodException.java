package com.github.sarxos.ha.deployment.errors;

import static com.github.sarxos.ha.deployment.utils.MessageUtils.substitute;

import java.util.Map;

import org.jboss.jandex.MethodInfo;


/**
 * A sensor method declares {@code @Sampling} with an invalid {@code every}. Fields with
 * {@code @Sampling} are checked as sampling entities, see {@link SamplingEntityException}.
 *
 * @author Bartosz Firyn (sarxos)
 */
@SuppressWarnings("serial")
public final class InvalidSamplingPeriodException extends ModelException {

	/**
	 * Creates the exception.
	 *
	 * @param message full sentences saying what is wrong, where, and what to change
	 */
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

		final var sensor = describe(method);
		final var values = Map.of(
			"sensor", sensor,
			"every", every);

		return new InvalidSamplingPeriodException(substitute("""
			Sensor method ${sensor} has @Sampling(every = "${every}"), which is not a positive \
			period. Use a period such as 60s, 5m or PT1H.""", values));
	}
}
