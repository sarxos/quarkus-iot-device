package com.github.sarxos.ha.processor;

import static org.apache.commons.lang3.StringUtils.lowerCase;
import static org.apache.commons.lang3.StringUtils.upperCase;

import java.util.Locale;
import java.util.regex.Pattern;


/**
 * Names of entities in the metamodel. The entity identifier must be the same as the one the
 * extension makes, so {@link #id(String)} is a copy of {@code Names.snake} from the runtime module.
 * The processor does not depend on the runtime module, because the application loads the processor
 * with all its dependencies into javac. A test checks that both conversions give the same result.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class EntityNames {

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

	/**
	 * Not used, the class has static methods only.
	 */
	private EntityNames() {
		// Static conversions only, nothing to instantiate.
	}

	/**
	 * Converts the name of an entity field or method to the entity identifier, for example
	 * {@code liquidLevel} to {@code liquid_level}.
	 *
	 * @param member the name of the field or method, in camel case
	 * @return Entity identifier in snake case
	 */
	static String id(final String member) {

		final var snake = WORD_START
			.matcher(member)
			.replaceAll("_");

		return lowerCase(snake, Locale.ROOT);
	}

	/**
	 * Converts the entity identifier to the name of its constant, for example {@code liquid_level}
	 * to {@code LIQUID_LEVEL}.
	 *
	 * @param id the entity identifier
	 * @return Constant name in upper snake case
	 */
	static String constant(final String id) {
		return upperCase(id, Locale.ROOT);
	}
}
