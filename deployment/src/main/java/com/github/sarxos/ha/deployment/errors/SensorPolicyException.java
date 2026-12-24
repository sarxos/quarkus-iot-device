package com.github.sarxos.ha.deployment.errors;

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
		return new SensorPolicyException("""
			Sensor method %s has neither @Sampling nor @Computing, so the framework does not know \
			when to call it. Add @Sampling(every = "60s") when the method reads a value every \
			period, for example from hardware, or @Computing when it computes the value from other \
			entities of the device.""".formatted(describe(method)));
	}

	/**
	 * Creates the exception for a sensor method with both policies.
	 *
	 * @param method the sensor method
	 * @return New exception
	 */
	public static SensorPolicyException both(final MethodInfo method) {
		return new SensorPolicyException("""
			Sensor method %s has both @Sampling and @Computing. Keep @Sampling when the method \
			reads a value every period, or @Computing when it computes the value from other \
			entities of the device.""".formatted(describe(method)));
	}

	/**
	 * Creates the exception for a policy on a field or method that declares no entity.
	 *
	 * @param member the field or method
	 * @param policy simple name of the policy annotation, for example {@code Sampling}
	 * @return New exception
	 */
	public static SensorPolicyException withoutEntity(final AnnotationTarget member, final String policy) {
		return new SensorPolicyException("""
			%s has @%s, but it is not an entity, so the framework ignores the policy. \
			Add @Sensor or @BinarySensor, or remove @%s.""".formatted(describe(member), policy, policy));
	}
}
