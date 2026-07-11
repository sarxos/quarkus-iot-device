package com.github.sarxos.ha.api;

/**
 * Address of an entity, as transports receive it in topics and messages.
 *
 * @author Bartosz Firyn (sarxos)
 * @param device device identifier, or {@code null} when the entity identifier is unique
 * @param entity entity identifier
 */
public record EntityAddress(String device, String entity) {

	@Override
	public String toString() {

		if (device == null) {
			return entity;
		}

		return device + "." + entity;
	}
}
