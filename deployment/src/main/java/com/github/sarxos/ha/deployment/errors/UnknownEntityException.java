package com.github.sarxos.ha.deployment.errors;

import static org.apache.commons.lang3.StringUtils.capitalize;

import java.util.Collection;

import org.jboss.jandex.MethodParameterInfo;

import com.github.sarxos.ha.api.Entity;


/**
 * An observer or a reducer parameter selects, with {@link Entity}, an entity that does not exist.
 * Such an observer is never called, and such a reducer never runs, usually because of a typo.
 *
 * @author Bartosz Firyn (sarxos)
 */
@SuppressWarnings("serial")
public final class UnknownEntityException extends ModelException {

	private UnknownEntityException(final String message) {
		super(message);
	}

	/**
	 * Creates the exception for an observer of an unknown entity.
	 *
	 * @param parameter the observed event parameter
	 * @param entityId the unknown entity identifier
	 * @param known identifiers of all entities of all devices
	 * @return New exception
	 */
	public static UnknownEntityException observer(
		final MethodParameterInfo parameter,
		final String entityId,
		final Collection<String> known) {

		final var observer = describe(parameter);
		final var knownIds = String.join(", ", known);

		return new UnknownEntityException("""
			Observer %s observes entity '%s', but no device has such an entity. \
			Known entities are: %s. \
			Fix the identifier in @Entity.""".formatted(
			observer,
			entityId,
			knownIds));
	}

	/**
	 * Creates the exception for a reducer parameter that reads an unknown entity.
	 *
	 * @param parameter the parameter of the reducer method
	 * @param entityId the unknown entity identifier
	 * @param known identifiers of the entities of the device
	 * @return New exception
	 */
	public static UnknownEntityException reducerInput(
		final MethodParameterInfo parameter,
		final String entityId,
		final Collection<String> known) {

		final var input = capitalize(describeParameter(parameter));
		final var knownIds = String.join(", ", known);

		return new UnknownEntityException("""
			%s reads entity '%s', but the device has no such entity. \
			Known entities are: %s. Fix the identifier in @Entity.""".formatted(
			input,
			entityId,
			knownIds));
	}
}
