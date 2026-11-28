package com.github.sarxos.ha.deployment.errors;

import org.jboss.jandex.FieldInfo;


/**
 * An entity field is declared in a class that is not a device, nor a superclass of one. The field
 * would never become an entity.
 *
 * @author Bartosz Firyn (sarxos)
 */
@SuppressWarnings("serial")
public final class DeviceMissingException extends ModelException {

	/**
	 * Creates the exception.
	 *
	 * @param field the entity field outside any device
	 */
	public DeviceMissingException(final FieldInfo field) {
		super(message(field));
	}

	private static String message(final FieldInfo field) {

		final var entity = describe(field);
		final var owner = owner(field);
		final var ownerName = owner.name();
		final var ownerSimpleName = owner.simpleName();

		return """
			Entity field %s is declared in %s, which is not a device. \
			Annotate %s with @HaDevice, or move the field to a device class.""".formatted(
			entity,
			ownerName,
			ownerSimpleName);
	}
}
