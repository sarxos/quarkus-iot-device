package com.github.sarxos.ha.runtime;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import com.github.sarxos.ha.runtime.DeviceMessage.EndRestore;
import com.github.sarxos.ha.runtime.DeviceMessage.ReadSensors;
import com.github.sarxos.ha.runtime.DeviceMessage.RestoreValue;
import com.github.sarxos.ha.runtime.DeviceMessage.SetValue;
import com.github.sarxos.ha.runtime.DeviceMessage.StartDevice;


/**
 * The first behavior of every device. The device collects its values from before the restart, for
 * example the values retained by the MQTT broker, until all of them come, or until the restore
 * window ends.
 * <p>
 * The protocol:
 * <ol>
 * <li>Collect - each {@link RestoreValue} of an awaited entity is recorded. The first value of an
 * entity wins, a later one on the same entity is ignored.</li>
 * <li>Reject - each {@link SetValue} is rejected with a reason. If it took effect, it would be
 * checked against the initial values instead of the restored ones, and the restore would then
 * overwrite it with an older value.</li>
 * <li>End - when the last awaited value comes, or {@link EndRestore} comes, the device becomes
 * {@link Initializing} with the collected values. It never happens before {@link StartDevice}, which
 * comes at the end of the start of the application, because the beans that give the sensor values
 * are not ready earlier.</li>
 * </ol>
 * Not thread safe. The registry calls it only under its lock.
 */
final class Restoring implements DeviceBehavior {

	private static final String REASON = """
		The device is initializing. It waits for its values from before the restart, so try again \
		in a moment.""";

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
	 * True when the application has ended its start, so the device can read its sensors.
	 */
	private boolean isStarted;

	/**
	 * Creates the behavior.
	 *
	 * @param deviceId device identifier
	 * @param entities entities that wait for their values, empty when the device awaits nothing
	 */
	Restoring(final String deviceId, final Collection<EntityState<?>> entities) {
		this.deviceId = deviceId;
		this.awaiting = new LinkedHashSet<>(entities);
	}

	@Override
	public Transition receive(final DeviceMessage message, final DeviceContext context) {
		return switch (message) {
			case SetValue _ -> Transition.stay(this, CommandResult.rejected(REASON));
			case RestoreValue value -> collect(value);
			case StartDevice _ -> start();
			case EndRestore _ -> end();
			case ReadSensors _ -> Transition.stay(this, CommandResult.rejected(REASON));
		};
	}

	@Override
	public boolean isComputing(final EntityState<?> node) {
		return false;
	}

	private Transition collect(final RestoreValue value) {

		final var state = value.state();

		// The entity does not await a value. It is not persistent, for example a sensor, a switch
		// with @Transient or a switch with @When. Or it already got its value, and this is a second
		// message for the same entity, so the first value is kept.

		if (!awaiting.remove(state)) {
			return Transition.stay(this, CommandResult.rejected("The entity awaits no value"));
		}

		received.put(state, value.raw());

		return endWhenComplete();
	}

	private Transition start() {

		isStarted = true;

		return endWhenComplete();
	}

	private Transition endWhenComplete() {

		final var isComplete = isStarted && awaiting.isEmpty();

		if (isComplete) {
			return end();
		} else {
			return Transition.stay(this, CommandResult.accepted());
		}
	}

	private Transition end() {
		return Transition.become(new Initializing(deviceId, received), CommandResult.accepted());
	}
}
