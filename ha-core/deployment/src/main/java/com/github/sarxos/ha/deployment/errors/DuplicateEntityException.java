package com.github.sarxos.ha.deployment.errors;

import static java.util.stream.Collectors.joining;

import java.util.List;

import org.jboss.jandex.FieldInfo;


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
	 * @param fields all fields mapping to the identifier
	 */
	public DuplicateEntityException(final String deviceId, final String entityId, final List<FieldInfo> fields) {
		super("""
			Device %s has %s fields that map to the same entity %s: %s. \
			Rename the fields so that each one maps to its own entity.""".formatted(
			deviceId,
			fields.size(),
			entityId,
			describeAll(fields)));
	}

	private static String describeAll(final List<FieldInfo> fields) {
		return fields
			.stream()
			.map(ModelException::describe)
			.collect(joining(", "));
	}
}
