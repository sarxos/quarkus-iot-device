package com.github.sarxos.ha.deployment.errors;

import static com.github.sarxos.ha.deployment.utils.MessageUtils.substitute;

import java.util.Map;

import org.jboss.jandex.MethodInfo;


/**
 * An entity method that the framework cannot call. Only a sensor can be a method, and the
 * framework calls it without arguments on the device bean.
 *
 * @author Bartosz Firyn (sarxos)
 */
@SuppressWarnings("serial")
public final class InvalidEntityMethodException extends ModelException {

	/**
	 * Creates the exception.
	 *
	 * @param message full sentences saying what is wrong, where, and what to change
	 */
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

		final var entity = describe(method);
		final var values = Map.of(
			"entity", entity,
			"annotation", annotation);

		return new InvalidEntityMethodException(substitute("""
			Entity ${entity} is a method with @${annotation}, but only @Sensor and @BinarySensor \
			can be a method. Declare the entity as a State field, or use @Sensor or @BinarySensor.\
			""", values));
	}

	/**
	 * Creates the exception for a sensor method with parameters.
	 *
	 * @param method the sensor method
	 * @return New exception
	 */
	public static InvalidEntityMethodException withParameters(final MethodInfo method) {

		final var sensor = describe(method);
		final var values = Map.of("sensor", sensor);

		return new InvalidEntityMethodException(substitute("""
			Sensor method ${sensor} has parameters, but the framework calls it without arguments. \
			Remove the parameters.""", values));
	}

	/**
	 * Creates the exception for a private sensor method.
	 *
	 * @param method the sensor method
	 * @return New exception
	 */
	public static InvalidEntityMethodException privateMethod(final MethodInfo method) {

		final var sensor = describe(method);
		final var values = Map.of("sensor", sensor);

		return new InvalidEntityMethodException(substitute("""
			Sensor method ${sensor} is private, so the framework cannot call it. \
			Make the method package-private, protected or public.""", values));
	}
}
