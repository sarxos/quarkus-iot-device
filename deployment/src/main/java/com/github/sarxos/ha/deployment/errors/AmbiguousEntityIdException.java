package com.github.sarxos.ha.deployment.errors;

import static com.github.sarxos.ha.deployment.utils.MessageUtils.substitute;
import static java.util.stream.Collectors.joining;

import java.util.Map;
import java.util.Map.Entry;

import org.jboss.jandex.AnnotationTarget;

import com.github.sarxos.ha.api.EntityAddress;


/**
 * Entities of different devices get the same identifier in Home Assistant. Home Assistant joins
 * the device identifier and the entity identifier with an underscore, and both can have
 * underscores, so device {@code tank} with entity {@code level_max} and device {@code tank_level}
 * with entity {@code max} both give {@code tank_level_max}. Home Assistant then keeps only one of
 * them, or gives the other one a changed identifier.
 *
 * @author Bartosz Firyn (sarxos)
 */
@SuppressWarnings("serial")
public final class AmbiguousEntityIdException extends ModelException {

	/**
	 * Message of the exception. Placeholders are the shared identifier {@code objectId} and the
	 * list of entities {@code described}.
	 */
	private static final String MESSAGE = """
		Entities of different devices get the same Home Assistant id "${objectId}": ${described}. \
		Home Assistant cannot tell them apart. Change the id of one device or rename one member.""";

	/**
	 * Creates the exception.
	 *
	 * @param objectId the identifier that the entities share in Home Assistant
	 * @param entities the entities, by address, with the field or method that declares each one
	 */
	public AmbiguousEntityIdException(final String objectId, final Map<EntityAddress, AnnotationTarget> entities) {
		super(message(objectId, entities));
	}

	/**
	 * Makes the message.
	 *
	 * @param objectId the identifier that the entities share in Home Assistant
	 * @param entities the entities, by address, with the field or method that declares each one
	 * @return Message that names every entity
	 */
	private static String message(final String objectId, final Map<EntityAddress, AnnotationTarget> entities) {

		final var described = entities
			.entrySet()
			.stream()
			.map(AmbiguousEntityIdException::describeEntity)
			.collect(joining(", "));

		final var values = Map.of(
			"objectId", objectId,
			"described", described);

		return substitute(MESSAGE, values);
	}

	/**
	 * Describes one entity for the message, for example
	 * {@code entity level_max of device tank (com.example.Tank#levelMax)}.
	 *
	 * @param entity the entity address and its field or method
	 * @return Description of the entity
	 */
	private static String describeEntity(final Entry<EntityAddress, AnnotationTarget> entity) {

		final var address = entity.getKey();
		final var entityId = address.entity();
		final var deviceId = address.device();
		final var member = describe(entity.getValue());
		final var values = Map.of(
			"entityId", entityId,
			"deviceId", deviceId,
			"member", member);

		return substitute("entity ${entityId} of device ${deviceId} (${member})", values);
	}
}
