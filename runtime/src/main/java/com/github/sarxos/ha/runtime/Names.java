package com.github.sarxos.ha.runtime;

import static org.apache.commons.lang3.StringUtils.isBlank;
import static org.apache.commons.lang3.StringUtils.lowerCase;

import java.util.Locale;
import java.util.regex.Pattern;

import com.github.sarxos.ha.api.HaDevice;


/**
 * Naming conventions shared by all transports.
 *
 * @author Bartosz Firyn (sarxos)
 */
public final class Names {

	/**
	 * Place between a lower case letter or a digit and an upper case letter, for example
	 * {@code liquid|Level} or {@code level2|Max}. The look-behind {@code (?<=...)} checks the
	 * character before the place, the look-ahead {@code (?=...)} checks the character after it.
	 */
	private static final String AFTER_LOWER_CASE = "(?<=[a-z0-9])(?=[A-Z])";

	/**
	 * Place at the end of an abbreviation in upper case, when a new word follows, for example
	 * {@code HTTP|Server}. Before the place is an upper case letter, after it an upper case letter
	 * and a lower case letter.
	 */
	private static final String AFTER_ABBREVIATION = "(?<=[A-Z])(?=[A-Z][a-z])";

	/**
	 * Place where a new word of a camel case name starts. The pattern matches no characters, only
	 * the place between them, so a replacement adds {@code _} and removes nothing.
	 */
	private static final Pattern WORD_START = Pattern.compile(
		AFTER_LOWER_CASE + "|" + AFTER_ABBREVIATION);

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

		final var snake = WORD_START
			.matcher(camel)
			.replaceAll("_");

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
	 * Returns the object identifier of an entity in Home Assistant, for example
	 * {@code beczkochron_01_pump}. Discovery sends it as the unique identifier, and the entity
	 * identifier is the component and this object identifier, for example
	 * {@code switch.beczkochron_01_pump}. Both identifiers can have underscores, so two different
	 * pairs can give the same object identifier. The build checks that this does not happen.
	 *
	 * @param deviceId the device identifier
	 * @param entityId the entity identifier within the device
	 * @return Object identifier in Home Assistant
	 */
	public static String objectId(final String deviceId, final String entityId) {
		return deviceId + "_" + entityId;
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
