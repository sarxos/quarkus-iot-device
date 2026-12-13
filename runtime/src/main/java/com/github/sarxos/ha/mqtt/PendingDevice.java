package com.github.sarxos.ha.mqtt;

import static java.util.Collections.unmodifiableMap;
import static java.util.Collections.unmodifiableSet;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import com.github.sarxos.ha.runtime.EntityState;


/**
 * A device that is not restored yet. It holds the two coordination buffers of the device - the
 * awaiting entities, which still await their retained value, and the received values. An entity
 * moves from the awaiting entities to the received values when its retained value comes. The
 * device is complete when no entity awaits its value.
 * <p>
 * Not thread safe, {@link RestorationCoordinator} synchronizes the access.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class PendingDevice {

	/**
	 * Device identifier.
	 */
	private final String deviceId;

	/**
	 * Entities that await their retained value, in the order they were added.
	 */
	private final Set<EntityState<?>> awaiting = new LinkedHashSet<>();

	/**
	 * Retained values received so far, by entity, in the order of arrival.
	 */
	private final Map<EntityState<?>, String> received = new LinkedHashMap<>();

	/**
	 * Creates a device without entities.
	 *
	 * @param deviceId device identifier
	 */
	PendingDevice(final String deviceId) {
		this.deviceId = deviceId;
	}

	/**
	 * Returns the device identifier.
	 *
	 * @return The device identifier
	 */
	String deviceId() {
		return deviceId;
	}

	/**
	 * Adds an entity that awaits its retained value.
	 *
	 * @param state the entity
	 */
	void expect(final EntityState<?> state) {
		awaiting.add(state);
	}

	/**
	 * Records the retained value of an entity, when the entity awaits it.
	 * <p>
	 * An entity that already got its value ignores the next ones. The broker sends a retained
	 * value once per subscription, so a second message on the same state topic comes from
	 * another source - the broker sends the retained values again after a reconnect, or another
	 * publisher (for example an old instance of the application that still runs) publishes a new
	 * state. The first value is kept, because it is the value the broker retained before the
	 * start, and the values of the device must come from the same moment.
	 *
	 * @param state the entity
	 * @param payload the retained value in wire format
	 * @return True when the value is recorded, false when the entity does not await a value
	 */
	boolean receive(final EntityState<?> state, final String payload) {

		if (!awaiting.remove(state)) {
			return false;
		}

		received.put(state, payload);

		return true;
	}

	/**
	 * Tells whether all entities of the device got their retained value.
	 *
	 * @return True when no entity awaits its value
	 */
	boolean isComplete() {
		return awaiting.isEmpty();
	}

	/**
	 * Tells whether the entity is not restored yet, because it awaits its value, or because it
	 * got its value and the device is not restored yet.
	 *
	 * @param state the entity
	 * @return True when the entity awaits its value or has a received value
	 */
	boolean contains(final EntityState<?> state) {
		return awaiting.contains(state) || received.containsKey(state);
	}

	/**
	 * Returns the retained values received so far.
	 *
	 * @return The values by entity, in the order of arrival, read only
	 */
	Map<EntityState<?>, String> values() {
		return unmodifiableMap(received);
	}

	/**
	 * Tells whether the device got at least one retained value.
	 *
	 * @return True when some value was received
	 */
	boolean hasValues() {
		return !received.isEmpty();
	}

	/**
	 * Returns the entities that still await their retained value.
	 *
	 * @return The entities, in the order they were added, read only
	 */
	Set<EntityState<?>> awaiting() {
		return unmodifiableSet(awaiting);
	}
}
