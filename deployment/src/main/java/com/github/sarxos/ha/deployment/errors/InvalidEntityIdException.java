package com.github.sarxos.ha.deployment.errors;

import static com.github.sarxos.ha.deployment.utils.IdUtils.MAX_LENGTH;
import static com.github.sarxos.ha.deployment.utils.IdUtils.suggestId;
import static com.github.sarxos.ha.deployment.utils.MessageUtils.substitute;

import java.util.Map;

import org.jboss.jandex.AnnotationTarget;


/**
 * An entity has an identifier with characters that do not fit into MQTT topics and Home Assistant
 * entity identifiers. The identifier comes from the field or method name in snake case, and a Java
 * name can have letters such as {@code ś} or underscores at the start or the end.
 *
 * @author Bartosz Firyn (sarxos)
 */
@SuppressWarnings("serial")
public final class InvalidEntityIdException extends ModelException {

	/**
	 * Message of the exception. Placeholders are the member {@code where}, the identifier
	 * {@code id}, the longest length {@code maxLength} and a suggested identifier
	 * {@code suggestion}.
	 */
	private static final String MESSAGE = """
		Entity ${where} has id "${id}", which comes from its name. That id is not made of at most \
		${maxLength} lower case letters, digits and single underscores. The id becomes part of MQTT \
		topics and Home Assistant entity ids. Rename the member, so that its id is for example \
		"${suggestion}".""";

	/**
	 * Creates the exception.
	 *
	 * @param member the field or method that declares the entity
	 * @param id the entity identifier
	 */
	public InvalidEntityIdException(final AnnotationTarget member, final String id) {
		super(message(member, id));
	}

	/**
	 * Makes the message.
	 *
	 * @param member the field or method that declares the entity
	 * @param id the entity identifier
	 * @return Message that names the member and suggests a valid identifier
	 */
	private static String message(final AnnotationTarget member, final String id) {

		final var where = describe(member);
		final var suggestion = suggestId(id);
		final var values = Map.of(
			"where", where,
			"id", id,
			"maxLength", MAX_LENGTH,
			"suggestion", suggestion);

		return substitute(MESSAGE, values);
	}
}
