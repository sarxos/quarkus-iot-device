package com.github.sarxos.ha.runtime;

import static com.github.sarxos.ha.utils.EntityUtils.isSetByReducer;
import static java.util.function.Predicate.not;
import static java.util.stream.Collectors.joining;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

import com.github.sarxos.ha.runtime.DeviceMessage.EndRestore;
import com.github.sarxos.ha.runtime.DeviceMessage.RestoreValue;
import com.github.sarxos.ha.runtime.DeviceMessage.SetValue;
import com.github.sarxos.ha.utils.EntityUtils;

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
 * keep. When the device rejects them, a device with numbers only keeps its initial values. A device
 * that also has switches or a reducer restores its values in parts, so one bad value does not cost
 * the other entities their values:
 * <ol>
 * <li>all numbers together, because they can depend on each other (eco below comfort),</li>
 * <li>then each switch and the state of the reducer alone, in the order the values came.</li>
 * </ol>
 * Each part goes through the same validation as a command, so the rules of the device hold after
 * each part. A part that the device rejects keeps its initial values.
 * <p>
 * The reducer of the device does not run during the restore, see
 * {@link DeviceRegistry#isRestoring}. So the entities it sets do not show the truth yet, and they
 * are not published either. Otherwise Home Assistant would see for a moment that a failure is
 * gone, although the state with this failure is about to come back.
 * <p>
 * Each queued order gets its final result with {@link DeviceContext#complete}. A failure of the
 * restore or of a queued order is logged, and the device still becomes {@link Running}. Otherwise
 * it would queue its orders without end.
 * <p>
 * Not thread safe. The registry calls it only under its lock.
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
		return awaiting.contains(state) || received.containsKey(state) || isSetByReducer(state);
	}

	private Transition enqueue(final SetValue order) {

		queue.add(order);

		Log.debugf("Command %s=%s from %s waits until the device is ready",
			order.address(), order.raw(), order.source());

		return Transition.stay(this, CommandResult.queued());
	}

	private Transition collect(final RestoreValue value, final DeviceContext context) {

		final var state = value.state();

		// The entity does not await a value. It is not persistent, for example a sensor, a switch
		// with @Transient or a switch with @When. Or it already got its value, and this is a second
		// message for the same entity, so the first value is kept.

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

	/**
	 * Restores the received values. First all values together. When the device rejects them, and
	 * they have more than one part, the values are restored in parts.
	 *
	 * @param context access to the registry
	 */
	private void restore(final DeviceContext context) {

		final var values = toLogFormat(received);
		final var rejection = tryRestore(received, context);
		final var isRestored = rejection.isEmpty();

		if (isRestored) {
			Log.infof("Restored values of device %s from the broker - %s", deviceId, values);
			return;
		}

		final var reason = rejection.get();
		final var hasSmallerParts = hasSmallerParts();

		// Numbers can depend on each other, so a device with numbers only has no smaller part
		// to try. It keeps its initial values.

		if (!hasSmallerParts) {
			Log.warnf("""
				Values of device %s retained by the broker were rejected, so the device keeps \
				its initial values. Values - %s. Reason - %s""",
				deviceId, values, reason);
			return;
		}

		Log.warnf("""
			Values of device %s retained by the broker were rejected together, so they \
			are restored in parts. Values - %s. Reason - %s""",
			deviceId, values, reason);

		restoreInParts(context);
	}

	/**
	 * Restores the received values in parts, after the device rejected them together. First all
	 * numbers in one part, because a rule can need several of them (eco below comfort). Then each
	 * switch and the state of the reducer alone, so a switch that breaks a rule, or a state that no
	 * longer exists in the code, keeps only its own initial value. Each part is validated against
	 * the values that are committed at that moment, so the rules of the device hold after each part.
	 *
	 * @param context access to the registry
	 */
	private void restoreInParts(final DeviceContext context) {

		final var numbers = receivedWhere(EntityUtils::isNumericEntity);
		final var others = receivedWhere(not(EntityUtils::isNumericEntity));

		final var hasNumbers = !numbers.isEmpty();

		if (hasNumbers) {
			restorePart(numbers, context);
		}

		for (final var entry : others.entrySet()) {

			final var state = entry.getKey();
			final var raw = entry.getValue();
			final var single = Map.<EntityState<?>, String> of(state, raw);

			restorePart(single, context);
		}
	}

	/**
	 * Restores one part of the received values and logs the result.
	 *
	 * @param part the values of the part, in wire format, by entity
	 * @param context access to the registry
	 */
	private void restorePart(final Map<EntityState<?>, String> part, final DeviceContext context) {

		final var values = toLogFormat(part);
		final var rejection = tryRestore(part, context);
		final var isRestored = rejection.isEmpty();

		if (isRestored) {
			Log.infof("Restored values of device %s from the broker - %s", deviceId, values);
			return;
		}

		final var reason = rejection.get();

		Log.warnf("""
			Values of device %s retained by the broker were rejected, so these entities keep \
			their initial values. Values - %s. Reason - %s""",
			deviceId, values, reason);
	}

	/**
	 * Restores values together. A failure of the validation, for example an exception in a rule,
	 * is logged and counts as a rejection, so the caller can still try a smaller part.
	 *
	 * @param values the values, in wire format, by entity
	 * @param context access to the registry
	 * @return The reason of the rejection, empty when the values are restored
	 */
	private Optional<String> tryRestore(final Map<EntityState<?>, String> values, final DeviceContext context) {
		try {
			return reasonOf(context.restore(values));
		} catch (final RuntimeException | StackOverflowError e) {

			final var logValues = toLogFormat(values);

			Log.errorf(e, """
				Values of device %s retained by the broker could not be restored, so these \
				entities keep their initial values. Values - %s""", deviceId, logValues);

			return Optional.of("The restore failed, the application log has the cause");
		}
	}

	/**
	 * Returns the reason of a rejected restore.
	 *
	 * @param result the result of the restore
	 * @return The reason, empty when the values are restored
	 */
	private static Optional<String> reasonOf(final CommandResult result) {
		if (result instanceof CommandResult.Rejected rejected) {
			return Optional.of(rejected.reason());
		} else {
			return Optional.empty();
		}
	}

	/**
	 * Checks whether the received values can be restored in smaller parts. All numbers are one
	 * part, and every other value is a part of its own.
	 *
	 * @return True when there is more than one value, and at least one is not a number
	 */
	private boolean hasSmallerParts() {

		final var hasOthers = received
			.keySet()
			.stream()
			.anyMatch(not(EntityUtils::isNumericEntity));

		return hasOthers && received.size() > 1;
	}

	/**
	 * Selects the received values of some entities, in the order they came.
	 *
	 * @param filter selects the entities
	 * @return The selected values, in wire format, by entity
	 */
	private Map<EntityState<?>, String> receivedWhere(final Predicate<EntityState<?>> filter) {

		final var selected = new LinkedHashMap<EntityState<?>, String>();

		for (final var entry : received.entrySet()) {

			final var state = entry.getKey();
			final var isSelected = filter.test(state);

			if (isSelected) {
				selected.put(state, entry.getValue());
			}
		}

		return selected;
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
