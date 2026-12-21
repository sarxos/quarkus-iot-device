package com.github.sarxos.ha.runtime;

import static java.util.stream.Collectors.joining;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.github.sarxos.ha.runtime.DeviceMessage.EndRestore;
import com.github.sarxos.ha.runtime.DeviceMessage.RestoreValue;
import com.github.sarxos.ha.runtime.DeviceMessage.SetValue;

import io.quarkus.logging.Log;


/**
 * The behavior of a device that restores its values from before the restart, for example the values
 * retained by the MQTT broker. The device has it from the start of the application until all its
 * values come, or until the restore window ends.
 * <p>
 * The protocol:
 * <ol>
 * <li>Collect - each {@link RestoreValue} of an awaited entity is recorded. The first value of an
 * entity wins, a later one on the same entity is ignored.</li>
 * <li>Queue - each {@link SetValue} waits in a queue, in the order it came. If it took effect at
 * once, it would be checked against the initial values instead of the restored ones, and the
 * restore would then overwrite it with an older value.</li>
 * <li>End - when the last awaited value comes, or {@link EndRestore} comes, the values restore all
 * together, then the queued orders take effect one by one, then the device becomes {@link Running}.
 * The registry then fires {@link DeviceReadyEvent}.</li>
 * </ol>
 * The values restore together, because one value alone can break a rule that all values together
 * keep. When the device rejects them, it keeps its initial values.
 * <p>
 * Each queued order gets its final result with {@link DeviceContext#complete}. A failure of the
 * restore or of a queued order is logged, and the device still becomes {@link Running}. Otherwise
 * it would queue its orders without end.
 * <p>
 * Not thread safe. The registry calls it only under its lock.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class Restoring implements DeviceBehavior {

	private final String deviceId;

	/**
	 * Entities that still wait for their values.
	 */
	private final Set<EntityState<?>> awaiting;

	/**
	 * Values received so far, in wire format, by entity, in the order they came.
	 */
	private final Map<EntityState<?>, String> received = new LinkedHashMap<>();

	/**
	 * Orders that wait until the device is ready, in the order they came.
	 */
	private final List<SetValue> queue = new ArrayList<>();

	/**
	 * Creates the behavior.
	 *
	 * @param deviceId device identifier
	 * @param entities entities that wait for their values
	 */
	Restoring(final String deviceId, final Collection<EntityState<?>> entities) {
		this.deviceId = deviceId;
		this.awaiting = new LinkedHashSet<>(entities);
	}

	@Override
	public Transition receive(final DeviceMessage message, final DeviceContext context) {
		return switch (message) {
			case SetValue order -> enqueue(order);
			case RestoreValue value -> collect(value, context);
			case EndRestore _ -> end(context);
		};
	}

	@Override
	public boolean isHolding(final EntityState<?> state) {
		return awaiting.contains(state) || received.containsKey(state);
	}

	private Transition enqueue(final SetValue order) {

		queue.add(order);

		Log.debugf("Command %s=%s from %s waits until the device is ready",
			order.address(), order.raw(), order.source());

		return Transition.stay(this, CommandResult.queued());
	}

	private Transition collect(final RestoreValue value, final DeviceContext context) {

		final var state = value.state();

		// The entity does not await a value. It is not restored at all, for example a switch or a
		// sensor. Or it already got its value, and this is a second message for the same entity,
		// so the first value is kept.

		if (!awaiting.remove(state)) {
			return Transition.stay(this, CommandResult.rejected("The entity awaits no value"));
		}

		received.put(state, value.raw());

		if (!awaiting.isEmpty()) {
			return Transition.stay(this, CommandResult.accepted());
		}

		return end(context);
	}

	private Transition end(final DeviceContext context) {

		if (!received.isEmpty()) {
			restore(context);
		}

		// An order can come while the queue is replayed, for example from a rule that reacts to a
		// change. The device still restores, so the order is queued, and the loop takes it too.

		while (!queue.isEmpty()) {
			replay(queue.removeFirst(), context);
		}

		return Transition.become(Running.INSTANCE, CommandResult.accepted());
	}

	private void restore(final DeviceContext context) {

		final var values = toLogFormat(received);

		try {
			if (context.restore(received) instanceof CommandResult.Rejected rejected) {
				Log.warnf("""
					Values of device %s retained by the broker were rejected, so the device keeps \
					its initial values. Values - %s. Reason - %s""",
					deviceId, values, rejected.reason());
			} else {
				Log.infof("Restored values of device %s from the broker - %s", deviceId, values);
			}
		} catch (final RuntimeException | StackOverflowError e) {
			Log.errorf(e, """
				Values of device %s retained by the broker could not be restored, so the device \
				keeps its initial values. Values - %s""", deviceId, values);
		}
	}

	private static void replay(final SetValue order, final DeviceContext context) {

		final var result = execute(order, context);

		context.complete(order, result);
	}

	private static CommandResult execute(final SetValue order, final DeviceContext context) {

		final var address = order.address();
		final var raw = order.raw();
		final var source = order.source();

		try {
			return context.execute(order);
		} catch (final RuntimeException | StackOverflowError e) {
			Log.errorf(e, "Command %s=%s from %s failed after it waited until the device was ready",
				address, raw, source);
			return CommandResult.rejected("The command failed, the application log has the cause");
		}
	}

	private static String toLogFormat(final Map<EntityState<?>, String> values) {
		return values
			.entrySet()
			.stream()
			.map(Restoring::toLogFormat)
			.collect(joining(", "));
	}

	/**
	 * Describes one value for a log, for example {@code eco_temperature=22}.
	 */
	private static String toLogFormat(final Map.Entry<EntityState<?>, String> entry) {

		final var id = entry
			.getKey()
			.id();

		return id + "=" + entry.getValue();
	}
}
