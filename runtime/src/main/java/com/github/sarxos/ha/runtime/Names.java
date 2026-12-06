package com.github.sarxos.ha.runtime;

import static org.apache.commons.lang3.StringUtils.isBlank;
import static org.apache.commons.lang3.StringUtils.lowerCase;

import java.util.Locale;

import com.github.sarxos.ha.api.HaDevice;


/**
 * Naming conventions shared by all transports.
 *
 * @author Bartosz Firyn (sarxos)
 */
public final class Names {

	private Names() {
		// Utility class with static methods only, never instantiated.
	}

	/**
	 * Converts a Java name to snake case, for example {@code liquidLevel} to {@code liquid_level}
	 * and {@code Beczkochron} to {@code beczkochron}.
	 *
	 * @param camel name in camel case
	 * @return Name in snake case
	 */
	public static String snake(final String camel) {

		final var snake = camel
			.replaceAll("([a-z0-9])([A-Z])", "$1_$2")
			.replaceAll("([A-Z]+)([A-Z][a-z])", "$1_$2");

		return lowerCase(snake, Locale.ROOT);
	}

	/**
	 * Returns the identifier of a device. It is the declared one, or the class name in snake case
	 * when none is declared.
	 *
	 * @param declared identifier from {@link HaDevice#id()}, may be blank
	 * @param simpleName simple name of the device class
	 * @return Device identifier
	 */
	public static String deviceId(final String declared, final String simpleName) {

		if (isBlank(declared)) {
			return snake(simpleName);
		}

		return declared;
	}

	/**
	 * Converts an enum constant to its Home Assistant form, for example {@code TOTAL_INCREASING} to
	 * {@code total_increasing}.
	 *
	 * @param constant the enum constant
	 * @return Constant name in lower case
	 */
	static String lower(final Enum<?> constant) {
		return lowerCase(constant.name(), Locale.ROOT);
	}

	/**
	 * Same as {@link #lower(Enum)}, but returns {@code null} for the constant meaning "none".
	 *
	 * @param constant the enum constant
	 * @param none the constant that omits the attribute
	 * @return Constant name in lower case, or {@code null}
	 */
	static String lowerOrNull(final Enum<?> constant, final Enum<?> none) {

		if (constant == none) {
			return null;
		}

		return lower(constant);
	}
}
