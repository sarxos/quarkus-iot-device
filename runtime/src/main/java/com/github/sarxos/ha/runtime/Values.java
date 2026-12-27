package com.github.sarxos.ha.runtime;

import static org.apache.commons.lang3.StringUtils.trimToEmpty;
import static org.apache.commons.lang3.StringUtils.upperCase;

import java.math.BigDecimal;
import java.util.Locale;


/**
 * Conversion between typed entity values and their text form on the wire. Always locale neutral -
 * numbers use a dot and no grouping, booleans are {@code ON} and {@code OFF}. A record is a state of
 * a reducer, and its text form is its simple name, for example {@code Tripped}. The full form of a
 * state, which also has its components, is in {@link ReducerStateCodec}.
 */
public final class Values {

	private Values() {
		// Utility class with static methods only, never instantiated.
	}

	/**
	 * Formats a value for the wire.
	 *
	 * @param value the value, may be {@code null}
	 * @return Text form of the value, or {@code null} for a {@code null} value
	 */
	public static String format(final Object value) {
		return switch (value) {
			case null -> null;
			case Boolean b -> b ? "ON" : "OFF";
			case Double d -> plain(BigDecimal.valueOf(d));
			case Float f -> plain(BigDecimal.valueOf(f));
			case Record state -> nameOf(state);
			default -> value.toString();
		};
	}

	/**
	 * Returns a value as the clients of the application see it, for example in a WebSocket message.
	 * Only the state of a reducer differs from the value in Java - the clients see its name.
	 *
	 * @param value the value, may be {@code null}
	 * @return The name of a state, any other value as it is
	 */
	public static Object visible(final Object value) {
		if (value instanceof Record state) {
			return nameOf(state);
		} else {
			return value;
		}
	}

	/**
	 * Parses a value received from the wire.
	 *
	 * @param text the text form, may be {@code null}
	 * @param type the entity value type
	 * @return Parsed value of the given type
	 * @throws IllegalArgumentException when the text cannot be converted to the given type
	 */
	public static Object parse(final String text, final Class<?> type) {

		final var trimmed = trimToEmpty(text);

		try {
			return parseTrimmed(trimmed, type);
		} catch (final NumberFormatException | ArithmeticException e) {
			throw new IllegalArgumentException("Expected " + type.getSimpleName() + " but got '" + trimmed + "'");
		}
	}

	/**
	 * Converts a number, for example a configured initial value, to the entity value type.
	 *
	 * @param value the number
	 * @param type the entity value type, {@link Double}, {@link Integer} or {@link Long}
	 * @return Number of the given type
	 * @throws IllegalArgumentException when the type is not numeric
	 */
	public static Object fromDouble(final double value, final Class<?> type) {

		if (type == Double.class) {
			return value;
		}
		if (type == Integer.class) {
			return (int) Math.round(value);
		}
		if (type == Long.class) {
			return Math.round(value);
		}

		throw new IllegalArgumentException("Numeric entity must be Double, Integer or Long but is " + type.getName());
	}

	/**
	 * Converts a numeric entity value to a double.
	 *
	 * @param value value of a numeric entity
	 * @return The value as a double
	 */
	public static double toDouble(final Object value) {
		return ((Number) value).doubleValue();
	}

	private static Object parseTrimmed(final String text, final Class<?> type) {

		if (type == Boolean.class) {
			return parseBoolean(text);
		}
		if (type == Double.class) {
			return new BigDecimal(text).doubleValue();
		}
		if (type == Integer.class) {
			return new BigDecimal(text).intValueExact();
		}
		if (type == Long.class) {
			return new BigDecimal(text).longValueExact();
		}
		if (type == String.class) {
			return text;
		}

		throw new IllegalArgumentException("Unsupported value type " + type.getName());
	}

	/**
	 * Returns the name of a state of a reducer.
	 *
	 * @param state the state
	 * @return Simple name of the record, for example {@code Tripped}
	 */
	private static String nameOf(final Record state) {
		return state
			.getClass()
			.getSimpleName();
	}

	private static boolean parseBoolean(final String text) {
		return switch (upperCase(text, Locale.ROOT)) {
			case "ON", "TRUE", "1" -> true;
			case "OFF", "FALSE", "0" -> false;
			default -> throw new IllegalArgumentException("Expected ON or OFF but got '" + text + "'");
		};
	}

	private static String plain(final BigDecimal number) {
		return number
			.stripTrailingZeros()
			.toPlainString();
	}
}
