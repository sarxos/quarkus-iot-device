package com.github.sarxos.ha.mqtt;

import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

import com.github.sarxos.ha.runtime.EntityState;


/**
 * Coordinates the restoration of the values retained by the broker after start.
 * <p>
 * The broker sends retained values one by one, in an order it selects. One value alone can break
 * a rule of its device that all values of the device together keep. Thus the values of a device
 * are collected until all of them are received, and then they are restored together. When the
 * restore window ends, the values received so far are restored, also when some are missing.
 * <p>
 * The coordinator keeps one {@link PendingDevice} for each device that is not restored yet. It
 * holds the coordination buffers of the device - the awaiting entities and the received values.
 * The coordinator also keeps the end of the restore window, and tells whether the restoration
 * is active or over.
 * <p>
 * Thread safe, because retained values, ticks and changes come on different threads.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class RestorationCoordinator {

	/**
	 * Devices that are not restored yet, by device identifier. A device leaves the map when it is
	 * complete, or when the restore window is over.
	 */
	private final Map<String, PendingDevice> pendingDevicesById = new HashMap<>();

	/**
	 * End of the restore window. Until then, retained values are collected. At this time, the
	 * values received so far are restored.
	 */
	private Instant deadline = Instant.MIN;

	/**
	 * Starts the restoration. The entities await their retained values until the deadline.
	 *
	 * @param entities the entities to restore
	 * @param deadline end of the restore window
	 */
	synchronized void start(final Collection<EntityState<?>> entities, final Instant deadline) {
		this.deadline = deadline;
		entities.forEach(this::expect);
	}

	/**
	 * Tells whether the restoration is active, so retained values are still collected. Values are
	 * collected until {@link #drain()} takes the devices, also when they come after the deadline
	 * but before the tick that ends the restore window. Thus no value that came in time is lost.
	 *
	 * @return True when some device is not restored
	 */
	synchronized boolean isActive() {
		return !pendingDevicesById.isEmpty();
	}

	/**
	 * Tells whether the restore window is over, while some devices are not restored yet. Then
	 * {@link #drain()} takes them.
	 *
	 * @param now current time
	 * @return True when some device is not restored and the restore window is over
	 */
	synchronized boolean isOver(final Instant now) {
		return !pendingDevicesById.isEmpty() && !now.isBefore(deadline);
	}

	/**
	 * Receives a retained value. A value of an entity that does not await it, or that already
	 * has its value, is ignored.
	 *
	 * @param state the entity
	 * @param payload the retained value in wire format
	 * @param onPending called with the device identifier when the value of an awaiting entity is
	 *        recorded, under the lock, so {@link #drain()} cannot take the device in between. Do
	 *        not take the registry lock in it.
	 * @return The device when this was its last awaited value, otherwise empty
	 */
	synchronized Optional<PendingDevice> receive(
		final EntityState<?> state,
		final String payload,
		final Consumer<String> onPending) {

		final var deviceId = deviceIdOf(state);
		final var device = pendingDevicesById.get(deviceId);

		// The device is not pending. It was already restored, or the restore window is over and
		// drain() took it. Thus the value comes too late, and is ignored.

		if (device == null) {
			return Optional.empty();
		}

		// The entity does not await a value. It is not restored at all, for example a switch or a
		// sensor, whose retained state also comes on the state topics. Or it already got its
		// value, and this is a second message on the same topic - the first value is kept, see
		// PendingDevice#receive for where such a message comes from.

		if (!device.receive(state, payload)) {
			return Optional.empty();
		}

		// The value is recorded, so the device has values and is restored at the latest when the
		// restore window ends. Only now start the command buffer - the restore closes it.

		onPending.accept(deviceId);

		if (!device.isComplete()) {
			return Optional.empty();
		}

		pendingDevicesById.remove(deviceId);

		return Optional.of(device);
	}

	/**
	 * Tells whether the entity is not restored yet. Such an entity does not publish its state, so
	 * its value retained by the broker is not overwritten.
	 *
	 * @param state the entity
	 * @return True when the entity awaits its retained value, or has it but is not restored
	 */
	synchronized boolean isPending(final EntityState<?> state) {

		final var deviceId = deviceIdOf(state);
		final var device = pendingDevicesById.get(deviceId);

		return device != null && device.contains(state);
	}

	/**
	 * Takes all devices that are not restored at the end of the restore window, and makes the
	 * coordination buffers empty.
	 *
	 * @return The devices, each with the values received so far and the entities that got no
	 *         value
	 */
	synchronized List<PendingDevice> drain() {

		final var devices = List.copyOf(pendingDevicesById.values());

		pendingDevicesById.clear();

		return devices;
	}

	private void expect(final EntityState<?> state) {

		final var deviceId = deviceIdOf(state);
		final var device = pendingDevicesById.computeIfAbsent(deviceId, PendingDevice::new);

		device.expect(state);
	}

	private static String deviceIdOf(final EntityState<?> state) {
		return state
			.address()
			.device();
	}
}
