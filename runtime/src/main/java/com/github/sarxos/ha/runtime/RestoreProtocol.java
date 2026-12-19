package com.github.sarxos.ha.runtime;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.toList;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.runtime.DeviceMessage.EndRestore;


/**
 * The restore of all devices after a restart, and the only clock of the restore window. The steps:
 * <ol>
 * <li>{@link #initiate(Collection, Instant)} - each device with entities to restore gets the
 * {@link Restoring} behavior.</li>
 * <li>The values come one by one. Each device ends its restore when its last value comes.</li>
 * <li>{@link #end(Instant)} - when the window is over, the devices that still restore get
 * {@link EndRestore}, and the registry fires {@link RestoreEndedEvent}.</li>
 * </ol>
 * <p>
 * Not thread safe. The registry calls it only under its lock.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class RestoreProtocol {

	/**
	 * Phases of the restore.
	 */
	enum Phase {

		/**
		 * The restore did not start yet. Values that come now are kept until the start.
		 */
		WAITING,

		/**
		 * The restore runs until the deadline.
		 */
		RUNNING,

		/**
		 * The restore is over. Values that come now are ignored.
		 */
		ENDED
	}

	/**
	 * Current phase. Volatile, because {@link #isEnded()} is called without the registry lock.
	 */
	private volatile Phase phase = Phase.WAITING;

	/**
	 * End of the restore window, set at the start.
	 */
	private Instant deadline;

	/**
	 * Values that came before the start, in the order they came. The broker can send the retained
	 * values as soon as the channel connects. This can be before the start, and even before the
	 * devices and their entities exist, so the values are kept by address.
	 */
	private final List<EarlyValue> early = new ArrayList<>();

	/**
	 * Starts the restore.
	 *
	 * @param entities entities to restore, of any devices
	 * @param deadline end of the restore window
	 * @return The behavior for each device with entities to restore, by device identifier
	 */
	Map<String, DeviceBehavior> initiate(
		final Collection<EntityState<?>> entities,
		final Instant deadline) {

		this.deadline = deadline;
		this.phase = Phase.RUNNING;

		final var entitiesByDevice = entities
			.stream()
			.collect(groupingBy(RestoreProtocol::deviceIdOf, LinkedHashMap::new, toList()));
		final var behaviors = new LinkedHashMap<String, DeviceBehavior>();

		entitiesByDevice.forEach((deviceId, deviceEntities) -> behaviors
			.put(deviceId, new Restoring(deviceId, deviceEntities)));

		return behaviors;
	}

	/**
	 * Tells whether the restore is over, so later values are ignored. Safe without the registry
	 * lock.
	 *
	 * @return True after {@link #end(Instant)}
	 */
	boolean isEnded() {
		return phase == Phase.ENDED;
	}

	/**
	 * Tells whether the restore started, so values go to the devices at once.
	 *
	 * @return True after {@link #initiate(Collection, Instant)}
	 */
	boolean isStarted() {
		return phase != Phase.WAITING;
	}

	/**
	 * Ends the restore without a start, for example when no tick can end the window. Values that
	 * came before are dropped, and later values are ignored.
	 */
	void skip() {
		early.clear();
		phase = Phase.ENDED;
	}

	/**
	 * Keeps a value that came before the start.
	 *
	 * @param address address of the entity, which may not exist yet
	 * @param raw value in wire format
	 */
	void keep(final EntityAddress address, final String raw) {
		early.add(new EarlyValue(address, raw));
	}

	/**
	 * Takes the values that came before the start.
	 *
	 * @return The values in the order they came, the protocol keeps none of them
	 */
	List<EarlyValue> takeEarly() {

		final var values = List.copyOf(early);

		early.clear();

		return values;
	}

	/**
	 * Tells whether the restore window is over.
	 *
	 * @param now current time
	 * @return True from the deadline until {@link #end(Instant)}
	 */
	boolean isOver(final Instant now) {
		return phase == Phase.RUNNING && !now.isBefore(deadline);
	}

	/**
	 * Ends the restore.
	 *
	 * @param now current time
	 * @return The directive for all devices - those that still restore end it, others ignore it
	 */
	EndRestore end(final Instant now) {

		phase = Phase.ENDED;

		return new EndRestore(now);
	}

	private static String deviceIdOf(final EntityState<?> state) {
		return state
			.address()
			.device();
	}

	/**
	 * A value that came before the start.
	 *
	 * @param address address of the entity
	 * @param raw value in wire format
	 */
	record EarlyValue(
		EntityAddress address,
		String raw) {}
}
