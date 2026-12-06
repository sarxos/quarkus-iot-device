package com.github.sarxos.ha.deployment.errors;

import java.util.Collection;

import org.jboss.jandex.MethodParameterInfo;

import com.github.sarxos.ha.api.Entity;


/**
 * An observer selects, with {@link Entity}, an entity that no device has.
 * Such an observer is never called, usually because of a typo.
 *
 * @author Bartosz Firyn (sarxos)
 */
@SuppressWarnings("serial")
public final class UnknownEntityException extends ModelException {

	/**
	 * Creates the exception.
	 *
	 * @param parameter the observed event parameter
	 * @param entityId the unknown entity identifier
	 * @param known identifiers of all entities of all devices
	 */
	public UnknownEntityException(
		final MethodParameterInfo parameter,
		final String entityId,
		final Collection<String> known) {

		super("""
			Observer %s observes entity '%s', but no device has such an entity. \
			Known entities are: %s. \
			Fix the identifier in @Entity.""".formatted(describe(parameter), entityId, String.join(", ", known)));
	}
}
