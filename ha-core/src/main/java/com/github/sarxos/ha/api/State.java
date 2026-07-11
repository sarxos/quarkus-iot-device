package com.github.sarxos.ha.api;

import java.time.Duration;


/**
 * Typed state of a single entity. Every effective change fires a {@link Changed} event. The value
 * type can be one of {@link Double}, {@link Integer}, {@link Long}, {@link Boolean} or
 * {@link String}.
 *
 * @author Bartosz Firyn (sarxos)
 * @param <T> value type
 */
public interface State<T> {

	/**
	 * Returns the entity identifier, for example {@code liquid_level}.
	 *
	 * @return Entity identifier
	 */
	String id();

	/**
	 * Returns the current effective value.
	 *
	 * @return Current value, or {@code null} when not known yet
	 */
	T get();

	/**
	 * Sets a new value. Fires {@link Changed} when the effective value changes.
	 *
	 * @param value the new value
	 */
	void set(T value);

	/**
	 * Returns the time since the last effective change, measured with {@link TimeService}.
	 *
	 * @return Time since the last change
	 */
	Duration age();
}
