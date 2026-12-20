package com.github.sarxos.ha.deployment.utils;

import static org.apache.commons.lang3.StringUtils.defaultIfEmpty;
import static org.apache.commons.lang3.StringUtils.left;
import static org.apache.commons.lang3.StringUtils.lowerCase;
import static org.apache.commons.lang3.StringUtils.stripAccents;

import java.util.Locale;
import java.util.regex.Pattern;


/**
 * Rules for identifiers of devices and entities. Both identifiers go into MQTT topics and into
 * the entity identifier in Home Assistant, for example {@code sensor.tank_01_level}, so they use
 * only the characters that Home Assistant keeps there.
 *
 * @author Bartosz Firyn (sarxos)
 */
public final class IdUtils {

	/**
	 * Valid identifier - words of lower case ASCII letters and digits, joined with single
	 * underscores. Matches {@code tank}, {@code tank_01} and {@code liquid_level}. Does not match
	 * {@code Tank}, {@code tank-01}, {@code _tank}, {@code tank_}, {@code tank__01} and
	 * {@code ciśnienie}, because Home Assistant does not accept them in an entity identifier.
	 */
	private static final Pattern VALID_ID = Pattern.compile("[a-z0-9]+(_[a-z0-9]+)*");

	/**
	 * Run of characters that cannot be in an identifier, for example {@code -}, {@code " "} or
	 * {@code "__"} in {@code garden-pump  2} or {@code tank__01}. A suggestion puts one underscore
	 * in place of each run.
	 */
	private static final Pattern INVALID_RUN = Pattern.compile("[^a-z0-9]+");

	/**
	 * Underscores at the start or at the end, for example in {@code _tank_}. A suggestion removes
	 * them.
	 */
	private static final Pattern EDGE_UNDERSCORES = Pattern.compile("^_+|_+$");

	/**
	 * Longest identifier. Home Assistant accepts entity identifiers of at most 255 characters. The
	 * longest one we make is the component, a dot, the device identifier, an underscore and the
	 * entity identifier, for example {@code binary_sensor.tank_leak}. With 64 characters for each
	 * identifier it has at most 143 characters, so it always fits.
	 */
	public static final int MAX_LENGTH = 64;

	/**
	 * German sharp s. It has no accent to strip, so it is written as {@link #SHARP_S_IN_ASCII}, the
	 * same as Home Assistant does ({@code Größe} gives {@code grosse}). The upper case form
	 * {@code ẞ} becomes this letter when the name is changed to lower case.
	 */
	private static final String SHARP_S = "ß";

	/**
	 * The letters that replace {@link #SHARP_S}.
	 */
	private static final String SHARP_S_IN_ASCII = "ss";

	/**
	 * Suggestion for a name that has no letter or digit at all, for example {@code ---}.
	 */
	private static final String FALLBACK = "id";

	private IdUtils() {
		// Utility class with static methods only, never instantiated.
	}

	/**
	 * Tells whether the identifier is valid for MQTT topics and Home Assistant entity identifiers.
	 *
	 * @param id the identifier
	 * @return True for at most {@link #MAX_LENGTH} lower case ASCII letters and digits in words
	 *         joined with single underscores
	 */
	public static boolean isValidId(final String id) {

		if (id.length() > MAX_LENGTH) {
			return false;
		}

		return VALID_ID
			.matcher(id)
			.matches();
	}

	/**
	 * Makes a valid identifier from an invalid one, close to what Home Assistant makes from a
	 * name. Letters lose their accents ({@code Żarówka} gives {@code zarowka}, {@code Größe} gives
	 * {@code grosse}), and each run of other characters becomes one underscore
	 * ({@code Garden-Pump 2} gives {@code garden_pump_2}). Letters without a Latin form, for
	 * example Cyrillic or Chinese, are dropped, because we do not transliterate whole alphabets.
	 * A too long identifier is cut to {@link #MAX_LENGTH} characters.
	 *
	 * @param id the invalid identifier
	 * @return Valid identifier
	 */
	public static String suggestId(final String id) {

		final var plain = stripAccents(id);
		final var lower = lowerCase(plain, Locale.ROOT);
		final var ascii = lower.replace(SHARP_S, SHARP_S_IN_ASCII);
		final var joined = INVALID_RUN
			.matcher(ascii)
			.replaceAll("_");
		final var shortened = left(joined, MAX_LENGTH);
		final var trimmed = EDGE_UNDERSCORES
			.matcher(shortened)
			.replaceAll("");

		return defaultIfEmpty(trimmed, FALLBACK);
	}
}
