package com.github.sarxos.ha.deployment.utils;

import java.util.Map;

import org.apache.commons.text.StringSubstitutor;


/**
 * Builds messages from templates with named placeholders, for example the messages of model errors
 * found at build time. A named placeholder such as {@code ${entity}} says which value goes where,
 * so a message with many values stays readable, and a change in the order of the values cannot put
 * a value in the wrong place.
 *
 * @author Bartosz Firyn (sarxos)
 */
public final class MessageUtils {

	private MessageUtils() {
		// Utility class with static methods only, never instantiated.
	}

	/**
	 * Fills the named placeholders of a message template, for example {@code ${entity}}, with the
	 * values of the same names. The name says which value goes where, so the order of the values
	 * does not matter, and one value can go to many places in the message.
	 * <p>
	 * A placeholder without a value throws {@link IllegalArgumentException}, so a typo in a name
	 * fails the tests of the message, instead of showing {@code ${entity}} to the device author.
	 * Values go into the message as they are. A value with {@code ${...}} in it, for example an
	 * identifier written by the device author, is not read as a placeholder. Write
	 * {@code $${name}} to keep a literal {@code ${name}} in the template.
	 *
	 * @param template the message with placeholders such as {@code ${entity}}
	 * @param values the values by placeholder name, written with their {@code toString()}
	 * @return Message with every placeholder replaced by its value
	 */
	public static String substitute(final String template, final Map<String, ?> values) {

		final var substitutor = new StringSubstitutor(values);

		substitutor.setEnableUndefinedVariableException(true);
		substitutor.setDisableSubstitutionInValues(true);

		return substitutor.replace(template);
	}
}
