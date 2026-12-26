package com.github.sarxos.ha.deployment.errors;

import static com.github.sarxos.ha.deployment.utils.MessageUtils.substitute;

import java.util.Map;

import org.jboss.jandex.AnnotationTarget;
import org.jboss.jandex.MethodInfo;


/**
 * The policy of a read-only entity is missing or wrong. The policy tells when the framework gets
 * the value: {@code @Sampling(every = ...)} every period, or {@code @Computing} when the inputs
 * change.
 *
 * @author Bartosz Firyn (sarxos)
 */
@SuppressWarnings("serial")
public final class SensorPolicyException extends ModelException {

	/**
	 * Creates the exception.
	 *
	 * @param message full sentences saying what is wrong, where, and what to change
	 */
	private SensorPolicyException(final String message) {
		super(message);
	}

	/**
	 * Creates the exception for a sensor method without a policy.
	 *
	 * @param method the sensor method
	 * @return New exception
	 */
	public static SensorPolicyException missing(final MethodInfo method) {

		final var sensor = describe(method);
		final var values = Map.of("sensor", sensor);

		return new SensorPolicyException(substitute("""
			Sensor method ${sensor} has neither @Sampling nor @Computing, so the framework does not \
			know when to call it. Add @Sampling(every = "60s") when the method reads a value every \
			period, for example from hardware, or @Computing when it computes the value from other \
			entities of the device.""", values));
	}

	/**
	 * Creates the exception for a sensor method with both policies.
	 *
	 * @param method the sensor method
	 * @return New exception
	 */
	public static SensorPolicyException both(final MethodInfo method) {

		final var sensor = describe(method);
		final var values = Map.of("sensor", sensor);

		return new SensorPolicyException(substitute("""
			Sensor method ${sensor} has both @Sampling and @Computing. Keep @Sampling when the \
			method reads a value every period, or @Computing when it computes the value from other \
			entities of the device.""", values));
	}

	/**
	 * Creates the exception for a policy on a field or method that declares no entity.
	 *
	 * @param member the field or method
	 * @param policy simple name of the policy annotation, for example {@code Sampling}
	 * @return New exception
	 */
	public static SensorPolicyException withoutEntity(final AnnotationTarget member, final String policy) {

		final var memberName = describe(member);
		final var values = Map.of(
			"memberName", memberName,
			"policy", policy);

		return new SensorPolicyException(substitute("""
			${memberName} has @${policy}, but it is not an entity, so the framework ignores the \
			policy. Add @Sensor or @BinarySensor, or remove @${policy}.""", values));
	}
}
