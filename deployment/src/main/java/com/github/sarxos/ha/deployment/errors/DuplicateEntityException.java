package com.github.sarxos.ha.deployment.errors;

import static com.github.sarxos.ha.deployment.utils.MessageUtils.substitute;
import static java.util.stream.Collectors.joining;

import java.util.List;
import java.util.Map;

import org.jboss.jandex.AnnotationTarget;


/**
 * Two fields of one device map to the same entity identifier, for example {@code liquidLevel} and
 * {@code liquid_level}.
 *
 * @author Bartosz Firyn (sarxos)
 */
@SuppressWarnings("serial")
public final class DuplicateEntityException extends ModelException {

	/**
	 * Creates the exception.
	 *
	 * @param deviceId the device identifier
	 * @param entityId the duplicated entity identifier
	 * @param members all fields and methods mapping to the identifier
	 */
	public DuplicateEntityException(
		final String deviceId,
		final String entityId,
		final List<AnnotationTarget> members) {

		super(message(deviceId, entityId, members));
	}

	/**
	 * Makes the message.
	 *
	 * @param deviceId the device identifier
	 * @param entityId the duplicated entity identifier
	 * @param members all fields and methods mapping to the identifier
	 * @return Message that names every member
	 */
	private static String message(
		final String deviceId,
		final String entityId,
		final List<AnnotationTarget> members) {

		final var count = members.size();
		final var described = describeAll(members);
		final var values = Map.of(
			"deviceId", deviceId,
			"count", count,
			"entityId", entityId,
			"described", described);

		return substitute("""
			Device ${deviceId} has ${count} members that map to the same entity ${entityId}: \
			${described}. Rename them so that each one maps to its own entity.""", values);
	}

	/**
	 * Describes the members for the message, for example
	 * {@code com.example.Tank#liquidLevel, com.example.Tank#liquid_level}.
	 *
	 * @param members the fields and methods
	 * @return Members separated with commas, in the given order
	 */
	private static String describeAll(final List<AnnotationTarget> members) {
		return members
			.stream()
			.map(ModelException::describe)
			.collect(joining(", "));
	}
}
