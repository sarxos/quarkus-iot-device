package com.github.sarxos.ha.deployment.errors;

import static com.github.sarxos.ha.deployment.utils.AnnotationTargetUtils.getDeclaringClass;
import static com.github.sarxos.ha.deployment.utils.MessageUtils.substitute;

import java.util.Map;

import org.jboss.jandex.AnnotationTarget;


/**
 * An entity field or method is declared in a class that is not a device, nor a superclass of one.
 * The member would never become an entity.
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

	/**
	 * Makes the message.
	 *
	 * @param member the entity field or method outside any device
	 * @return Message that names the member and its class
	 */
	private static String message(final AnnotationTarget member) {

		final var entity = describe(member);
		final var owner = getDeclaringClass(member);
		final var ownerName = owner.name();
		final var ownerSimpleName = owner.simpleName();
		final var values = Map.of(
			"entity", entity,
			"ownerName", ownerName,
			"ownerSimpleName", ownerSimpleName);

		return substitute("""
			Entity ${entity} is declared in ${ownerName}, which is not a device. \
			Annotate ${ownerSimpleName} with @HaDevice, or move the entity to a device class.""", values);
	}
}
