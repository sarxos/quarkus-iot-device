package com.github.sarxos.ha.deployment.errors;

import org.jboss.jandex.AnnotationTarget;


/**
 * An entity field or method is declared in a class that is not a device, nor a superclass of one.
 * The member would never become an entity.
 *
 * @author Bartosz Firyn (sarxos)
 */
@SuppressWarnings("serial")
public final class DeviceMissingException extends ModelException {

	/**
	 * Creates the exception.
	 *
	 * @param member the entity field or method outside any device
	 */
	public DeviceMissingException(final AnnotationTarget member) {
		super(message(member));
	}

	private static String message(final AnnotationTarget member) {

		final var entity = describe(member);
		final var owner = owner(member);
		final var ownerName = owner.name();
		final var ownerSimpleName = owner.simpleName();

		return """
			Entity %s is declared in %s, which is not a device. \
			Annotate %s with @HaDevice, or move the entity to a device class.""".formatted(
			entity,
			ownerName,
			ownerSimpleName);
	}
}
