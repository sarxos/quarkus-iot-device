package com.github.sarxos.ha.deployment.errors;

import org.jboss.jandex.FieldInfo;
import org.jboss.jandex.MethodInfo;


/**
 * A sensor declares a wrong {@code every} - a method has none or an invalid one, or a field has
 * one.
 *
 * @author Bartosz Firyn (sarxos)
 */
@SuppressWarnings("serial")
public final class InvalidSamplingPeriodException extends ModelException {

	private InvalidSamplingPeriodException(final String message) {
		super(message);
	}

	/**
	 * Creates the exception for a sensor method without {@code every}.
	 *
	 * @param method the sensor method
	 * @return New exception
	 */
	public static InvalidSamplingPeriodException missing(final MethodInfo method) {
		return new InvalidSamplingPeriodException("""
			Sensor method %s has no every, so the framework does not know how often to call it. \
			Set every, for example @Sensor(every = "60s").""".formatted(describe(method)));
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

	/**
	 * Creates the exception for a sensor field with {@code every}.
	 *
	 * @param field the sensor field
	 * @param every the declared period
	 * @return New exception
	 */
	public static InvalidSamplingPeriodException onField(final FieldInfo field, final String every) {
		return new InvalidSamplingPeriodException("""
			Sensor field %s has every = "%s", but the framework calls only sensor methods. \
			Remove every, or change the field into a sensor method.""".formatted(describe(field), every));
	}
}
