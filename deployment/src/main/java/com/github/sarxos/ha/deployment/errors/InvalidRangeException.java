package com.github.sarxos.ha.deployment.errors;

import org.jboss.jandex.FieldInfo;


/**
 * A number entity declares a range that cannot hold any value, a range or a step that is not a
 * finite number, a step that cannot move, or an initial value outside its range.
 *
 * @author Bartosz Firyn (sarxos)
 */
@SuppressWarnings("serial")
public final class InvalidRangeException extends ModelException {

	private InvalidRangeException(final String message) {
		super(message);
	}

	/**
	 * Creates the exception for a minimum or a maximum that is infinite or not a number.
	 * Home Assistant reads them as JSON, and JSON has no such numbers.
	 *
	 * @param field the number field
	 * @param min the declared minimum
	 * @param max the declared maximum
	 * @return New exception
	 */
	public static InvalidRangeException limitNotFinite(final FieldInfo field, final double min, final double max) {
		return new InvalidRangeException("""
			Number %s has min %s and max %s, but both must be finite numbers. \
			Set a limit that the device never reaches, for example 1000000.\
			""".formatted(describe(field), min, max));
	}

	/**
	 * Creates the exception for a minimum above the maximum.
	 *
	 * @param field the number field
	 * @param min the declared minimum
	 * @param max the declared maximum
	 * @return New exception
	 */
	public static InvalidRangeException minAboveMax(final FieldInfo field, final double min, final double max) {
		return new InvalidRangeException("""
			Number %s has min %s greater than max %s. \
			Set min below max.""".formatted(describe(field), min, max));
	}

	/**
	 * Creates the exception for an initial value outside the range.
	 *
	 * @param field the number field
	 * @param initial the declared initial value
	 * @param min the declared minimum
	 * @param max the declared maximum
	 * @return New exception
	 */
	public static InvalidRangeException initialOutside(
		final FieldInfo field,
		final double initial,
		final double min,
		final double max) {

		return new InvalidRangeException("""
			Number %s has initial value %s outside its range from %s to %s. \
			Set initial between min and max.""".formatted(describe(field), initial, min, max));
	}

	/**
	 * Creates the exception for a step that is zero, negative, infinite or not a number.
	 *
	 * @param field the number field
	 * @param step the declared step
	 * @return New exception
	 */
	public static InvalidRangeException stepNotPositive(final FieldInfo field, final double step) {
		return new InvalidRangeException("""
			Number %s has step %s, but the step must be a positive, finite number. \
			Set step to a positive number, for example 1.""".formatted(describe(field), step));
	}
}
