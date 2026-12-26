package com.github.sarxos.ha.deployment.errors;

import static com.github.sarxos.ha.deployment.utils.MessageUtils.substitute;
import static org.apache.commons.lang3.StringUtils.capitalize;

import java.util.Collection;
import java.util.Map;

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

	/**
	 * Creates the exception.
	 *
	 * @param message full sentences saying what is wrong, where, and what to change
	 */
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
		final var values = Map.of(
			"observer", observer,
			"entityId", entityId,
			"knownIds", knownIds);

		return new UnknownEntityException(substitute("""
			Observer ${observer} observes entity '${entityId}', but no device has such an entity. \
			Known entities are: ${knownIds}. \
			Fix the identifier in @Entity.""", values));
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
		final var values = Map.of(
			"input", input,
			"entityId", entityId,
			"knownIds", knownIds);

		return new UnknownEntityException(substitute("""
			${input} reads entity '${entityId}', but the device has no such entity. \
			Known entities are: ${knownIds}. Fix the identifier in @Entity.""", values));
	}
}
