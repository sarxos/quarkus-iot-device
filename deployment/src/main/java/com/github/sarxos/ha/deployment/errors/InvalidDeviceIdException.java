package com.github.sarxos.ha.deployment.errors;

import static com.github.sarxos.ha.deployment.utils.IdUtils.MAX_LENGTH;
import static com.github.sarxos.ha.deployment.utils.IdUtils.suggestId;
import static com.github.sarxos.ha.deployment.utils.MessageUtils.substitute;

import java.util.Map;

import org.jboss.jandex.ClassInfo;


/**
 * A device has an identifier with characters that do not fit into MQTT topics and Home Assistant
 * entity identifiers. Home Assistant would change such an identifier, for example {@code Bad-Id}
 * into {@code bad_id}, so the entity identifiers would not be predictable. The rule also covers an
 * identifier that the framework makes from the class name, because a class name can have letters
 * such as {@code ż}.
 *
 * @author Bartosz Firyn (sarxos)
 */
@SuppressWarnings("serial")
public final class InvalidDeviceIdException extends ModelException {

	/**
	 * Message for an identifier set in {@code @HaDevice(id)}. Placeholders are the class
	 * {@code name}, the identifier {@code id}, the longest length {@code maxLength} and a suggested
	 * identifier {@code suggestion}.
	 */
	private static final String DECLARED = """
		Device ${name} has id = "${id}", which is not made of at most ${maxLength} lower case \
		letters, digits and single underscores. The id becomes part of MQTT topics and Home \
		Assistant entity ids. Use an id such as "${suggestion}".""";

	/**
	 * Message for an identifier made from the class name. Placeholders are the class
	 * {@code name}, the identifier {@code id}, the longest length {@code maxLength} and a suggested
	 * identifier {@code suggestion}.
	 */
	private static final String DERIVED = """
		Device ${name} has no id, so its id "${id}" comes from the class name. That id is not made \
		of at most ${maxLength} lower case letters, digits and single underscores. The id becomes \
		part of MQTT topics and Home Assistant entity ids. Set @HaDevice(id = "${suggestion}") or \
		rename the class.""";

	/**
	 * Creates the exception.
	 *
	 * @param device the device class
	 * @param id the device identifier
	 * @param declared true when the identifier is set in {@code @HaDevice(id)}, false when it is
	 *            made from the class name
	 */
	public InvalidDeviceIdException(final ClassInfo device, final String id, final boolean declared) {
		super(declared ? declared(device, id) : derived(device, id));
	}

	/**
	 * Makes the message for an identifier set in {@code @HaDevice(id)}.
	 *
	 * @param device the device class
	 * @param id the device identifier
	 * @return Message that names the device and suggests a valid identifier
	 */
	private static String declared(final ClassInfo device, final String id) {

		final var name = device.name();
		final var suggestion = suggestId(id);
		final var values = Map.of(
			"name", name,
			"id", id,
			"maxLength", MAX_LENGTH,
			"suggestion", suggestion);

		return substitute(DECLARED, values);
	}

	/**
	 * Makes the message for an identifier made from the class name.
	 *
	 * @param device the device class
	 * @param id the device identifier
	 * @return Message that names the device and suggests a valid identifier
	 */
	private static String derived(final ClassInfo device, final String id) {

		final var name = device.name();
		final var suggestion = suggestId(id);
		final var values = Map.of(
			"name", name,
			"id", id,
			"maxLength", MAX_LENGTH,
			"suggestion", suggestion);

		return substitute(DERIVED, values);
	}
}
