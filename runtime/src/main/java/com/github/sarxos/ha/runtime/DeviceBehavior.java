package com.github.sarxos.ha.runtime;

import com.github.sarxos.ha.runtime.DeviceMessage.SetValue;


/**
 * What a device does with the messages it gets, in its current phase. Each device has one behavior
 * at a time. The registry gives each message to the behavior under the registry lock, and the
 * behavior returns a {@link Transition} with the behavior for the next message. Thus a behavior
 * never changes the behavior of its device as a side effect, and a transition cannot be forgotten.
 * <p>
 * The behavior also decides whether a message is valid now. A message that is not valid in the
 * current phase is ignored in one place, the {@code switch} of the behavior, instead of with flags
 * in many classes.
 * <p>
 * The behaviors and their transitions:
 *
 * <pre>
 *   start
 *     |
 *     v
 *   Restoring       SetValue - reject
 *     |             RestoreValue - collect
 *     |
 *     |  StartDevice came and no value is awaited, or EndRestore
 *     v
 *   Initializing    SetValue - reject
 *     |             StartDevice - read all sensors, compute, check the rules
 *     |             ReadSensors - the same with the sensors without a value or due
 *     |
 *     |  all sensors have values
 *     v
 *   Running         SetValue - take effect at once
 *                   RestoreValue, EndRestore - too late, ignored
 * </pre>
 *
 * When a device becomes {@link Running}, the registry fires the changes that waited, runs the first
 * step of its reducer and fires {@link DeviceReadyEvent}. A device does not wait for other devices.
 * <p>
 * Values that come before the start wait, and go to the devices at the start. When ticks are
 * disabled, no tick can end the restore window, so the restore is skipped, and all devices start
 * with their initial values.
 * <p>
 * A behavior runs under the registry lock. {@link Initializing} reads the sensors under this lock,
 * like the samplers do on each tick, so a slow sensor holds up the other devices.
 */
sealed interface DeviceBehavior permits Restoring, Initializing, Running {

	/**
	 * Handles a message.
	 *
	 * @param message the message, for example {@link SetValue}
	 * @param context the registry operations that the behavior can use
	 * @return The behavior for the next message, and the result for the sender
	 */
	Transition receive(DeviceMessage message, DeviceContext context);

	/**
	 * Checks whether the dependency graph can compute a node of the device now. Before the sensors
	 * have values, a computed sensor would only fail.
	 *
	 * @param node the state of a computed sensor, of a reducer or of an entity with {@code @When}
	 * @return True when the node can be computed
	 */
	boolean isComputing(EntityState<?> node);
}
