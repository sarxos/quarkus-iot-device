package com.github.sarxos.ha.deployment.errors;

import org.jboss.jandex.MethodInfo;


/**
 * An entity method that the framework cannot call. Only a sensor can be a method, and the
 * framework calls it without arguments on the device bean.
 *
 * @author Bartosz Firyn (sarxos)
 */
@SuppressWarnings("serial")
public final class InvalidEntityMethodException extends ModelException {

	private InvalidEntityMethodException(final String message) {
		super(message);
	}

	/**
	 * Creates the exception for an entity annotation other than {@code @Sensor} and
	 * {@code @BinarySensor} on a method. Such an entity takes commands, so it must be a field.
	 *
	 * @param method the entity method
	 * @param annotation simple name of the entity annotation, for example {@code Switch}
	 * @return New exception
	 */
	public static InvalidEntityMethodException notReadOnly(final MethodInfo method, final String annotation) {
		return new InvalidEntityMethodException("""
			Entity %s is a method with @%s, but only @Sensor and @BinarySensor can be a method. \
			Declare the entity as a State field, or use @Sensor or @BinarySensor.\
			""".formatted(describe(method), annotation));
	}

	/**
	 * Creates the exception for a sensor method with parameters.
	 *
	 * @param method the sensor method
	 * @return New exception
	 */
	public static InvalidEntityMethodException withParameters(final MethodInfo method) {
		return new InvalidEntityMethodException("""
			Sensor method %s has parameters, but the framework calls it without arguments. \
			Remove the parameters.""".formatted(describe(method)));
	}

	/**
	 * Creates the exception for a private sensor method.
	 *
	 * @param method the sensor method
	 * @return New exception
	 */
	public static InvalidEntityMethodException privateMethod(final MethodInfo method) {
		return new InvalidEntityMethodException("""
			Sensor method %s is private, so the framework cannot call it. \
			Make the method package-private, protected or public.""".formatted(describe(method)));
	}
}
