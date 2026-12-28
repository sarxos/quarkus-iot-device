package com.github.sarxos.ha.deployment.errors;

import static com.github.sarxos.ha.deployment.utils.MessageUtils.substitute;

import java.util.Map;

import org.jboss.jandex.AnnotationTarget;


/**
 * An entity declares an icon that is not in the form {@code prefix:name}, for example
 * {@code icon = "memory"} instead of {@code icon = "mdi:memory"}. Home Assistant would refuse the
 * entity.
 */
@SuppressWarnings("serial")
public final class InvalidIconException extends ModelException {

	/**
	 * Creates the exception.
	 *
	 * @param member the field or method that declares the entity
	 * @param icon the declared icon
	 */
	public InvalidIconException(final AnnotationTarget member, final String icon) {
		super(message(member, icon));
	}

	/**
	 * Makes the message.
	 *
	 * @param member the field or method that declares the entity
	 * @param icon the declared icon
	 * @return Message that names the member and shows a valid icon
	 */
	private static String message(final AnnotationTarget member, final String icon) {

		final var entity = describe(member);
		final var values = Map.of(
			"entity", entity,
			"icon", icon);

		return substitute("""
			Entity ${entity} has icon "${icon}", but Home Assistant accepts only icons in the form \
			prefix:name. Set the icon for example to "mdi:memory". The names of icons are at \
			https://pictogrammers.com/library/mdi/.""", values);
	}
}
