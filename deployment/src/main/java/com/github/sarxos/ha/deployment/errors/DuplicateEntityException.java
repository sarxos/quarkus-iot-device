package com.github.sarxos.ha.deployment.errors;

import static java.util.stream.Collectors.joining;

import java.util.List;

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

		super("""
			Device %s has %s members that map to the same entity %s: %s. \
			Rename them so that each one maps to its own entity.""".formatted(
			deviceId,
			members.size(),
			entityId,
			describeAll(members)));
	}

	private static String describeAll(final List<AnnotationTarget> members) {
		return members
			.stream()
			.map(ModelException::describe)
			.collect(joining(", "));
	}
}
