package com.github.sarxos.ha.runtime;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.SequencedMap;
import java.util.function.BiConsumer;

import com.github.sarxos.ha.api.Changed;


/**
 * Changes of the entities whose device is not ready yet. An observer of {@link Changed} may read any
 * entity of the device, and before the device is ready some of them have no value. So the changes
 * wait here, and the registry fires them when all entities have their values (a complete start).
 * <p>
 * An entity that changed many times has one held change, from its value before the first change to
 * its current value. This is also true while the changes are fired. When an observer of one change
 * sets an entity whose change still waits, both become one change.
 * <p>
 * Not thread safe. The registry calls it only under its lock.
 */
final class HeldChanges {

	/**
	 * A held change of one entity.
	 *
	 * @param oldValue the effective value before the first change, null when there was none
	 * @param source who made the last change
	 */
	record HeldChange(
		Object oldValue,
		String source) {

		/**
		 * Adds a later change of the same entity.
		 *
		 * @param later the later change
		 * @return The change from the first old value, made by the source of the later change
		 */
		HeldChange followedBy(final HeldChange later) {
			return new HeldChange(oldValue, later.source());
		}
	}

	/**
	 * Held changes by device identifier, then by entity, in the order of the first change of each
	 * entity.
	 */
	private final Map<String, SequencedMap<EntityState<?>, HeldChange>> changes = new HashMap<>();

	/**
	 * Holds a change until its device is ready.
	 *
	 * @param state the entity that changed
	 * @param oldValue the effective value before the change
	 * @param source who changed the value
	 */
	void hold(final EntityState<?> state, final Object oldValue, final String source) {

		final var deviceId = state
			.address()
			.device();

		changes
			.computeIfAbsent(deviceId, _ -> new LinkedHashMap<>())
			.merge(state, new HeldChange(oldValue, source), HeldChange::followedBy);
	}

	/**
	 * Checks whether a change of an entity waits.
	 *
	 * @param state the entity
	 * @return True when its change is held
	 */
	boolean isHeld(final EntityState<?> state) {

		final var deviceId = state
			.address()
			.device();

		return changes
			.getOrDefault(deviceId, new LinkedHashMap<>())
			.containsKey(state);
	}

	/**
	 * Gives out the held changes of a device that got ready, one by one. A change leaves this object
	 * just before its action, so the action can still add to the changes that wait.
	 *
	 * @param deviceId device identifier
	 * @param action takes each entity with its change
	 */
	void release(final String deviceId, final BiConsumer<EntityState<?>, HeldChange> action) {

		final var held = changes.getOrDefault(deviceId, new LinkedHashMap<>());

		while (!held.isEmpty()) {
			final var first = held.pollFirstEntry();
			action.accept(first.getKey(), first.getValue());
		}

		changes.remove(deviceId);
	}
}
