package com.github.sarxos.ha.api;

import java.time.Instant;

import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.ObservesAsync;


/**
 * Change of an entity value. Fired synchronously first (domain rules, {@link Observes}) and then
 * asynchronously (transports, {@link ObservesAsync}), qualified with {@link Entity}.
 *
 * @author Bartosz Firyn (sarxos)
 * @param <T> type of the entity value
 * @param device device identifier
 * @param entity entity identifier
 * @param oldValue previous effective value, may be {@code null}
 * @param newValue new effective value, may be {@code null}
 * @param at time of the change
 * @param source who caused the change, {@link #INTERNAL} or a transport identifier
 */
public record Changed<T>(String device, String entity, T oldValue, T newValue, Instant at, String source) {

	/**
	 * Source of changes made by the application itself.
	 */
	public static final String INTERNAL = "internal";

	/**
	 * Returns the address of the changed entity.
	 *
	 * @return Device and entity identifiers
	 */
	public EntityAddress address() {
		return new EntityAddress(device, entity);
	}

	/**
	 * Tells whether the change was requested from outside the application.
	 *
	 * @return True when the change came from Home Assistant, the UI or a test
	 */
	public boolean external() {
		return !INTERNAL.equals(source);
	}
}
