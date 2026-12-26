package com.github.sarxos.ha.deployment.errors;

import static com.github.sarxos.ha.deployment.utils.MessageUtils.substitute;

import java.util.Map;

import org.jboss.jandex.FieldInfo;


/**
 * A number entity declares a range that cannot hold any value, a range or a step that is not a
 * finite number, a step that cannot move, or an initial value outside its range.
 *
 * @author Bartosz Firyn (sarxos)
 */
@SuppressWarnings("serial")
public final class InvalidRangeException extends ModelException {

	/**
	 * Creates the exception.
	 *
	 * @param message full sentences saying what is wrong, where, and what to change
	 */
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

		final var number = describe(field);
		final var values = Map.of(
			"number", number,
			"min", min,
			"max", max);

		return new InvalidRangeException(substitute("""
			Number ${number} has min ${min} and max ${max}, but both must be finite numbers. \
			Set a limit that the device never reaches, for example 1000000.\
			""", values));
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

		final var number = describe(field);
		final var values = Map.of(
			"number", number,
			"min", min,
			"max", max);

		return new InvalidRangeException(substitute("""
			Number ${number} has min ${min} greater than max ${max}. \
			Set min below max.""", values));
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

		final var number = describe(field);
		final var values = Map.of(
			"number", number,
			"initial", initial,
			"min", min,
			"max", max);

		return new InvalidRangeException(substitute("""
			Number ${number} has initial value ${initial} outside its range from ${min} to ${max}. \
			Set initial between min and max.""", values));
	}

	/**
	 * Creates the exception for a step that is zero, negative, infinite or not a number.
	 *
	 * @param field the number field
	 * @param step the declared step
	 * @return New exception
	 */
	public static InvalidRangeException stepNotPositive(final FieldInfo field, final double step) {

		final var number = describe(field);
		final var values = Map.of(
			"number", number,
			"step", step);

		return new InvalidRangeException(substitute("""
			Number ${number} has step ${step}, but the step must be a positive, finite number. \
			Set step to a positive number, for example 1.""", values));
	}
}
