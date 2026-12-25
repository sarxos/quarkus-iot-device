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
 * A behavior runs under the registry lock, so it must not wait for IO.
 * <p>
 * The behaviors and their transitions:
 * 
 * <pre>
 *            startRestore (device has persistent entities)
 *   start --------------------------------------------------&gt; Restoring
 *     |                                                          |  SetValue - queue
 *     | no persistent entities                                   |  RestoreValue - collect
 *     v                                                          |
 *   Running &lt;-------------------------------------------------+
 *     |      last value came, or EndRestore - restore the values,
 *     |      replay the queue, then the registry fires DeviceReadyEvent
 *     |
 *     |  SetValue - take effect at once
 *     |  RestoreValue, EndRestore - too late, ignored
 * </pre>
 *
 * Values that come before the start wait, and go to the devices at the start. When ticks are
 * disabled, no tick can end the restore window, so the restore is skipped, and all devices start
 * {@link Running} with their initial values.
 *
 * @author Bartosz Firyn (sarxos)
 */
sealed interface DeviceBehavior permits Running, Restoring {

	/**
	 * Handles a message.
	 *
	 * @param message the message, for example {@link SetValue}
	 * @param context the registry operations that the behavior can use
	 * @return The behavior for the next message, and the result for the sender
	 */
	Transition receive(DeviceMessage message, DeviceContext context);

	/**
	 * Tells whether the state of an entity must not be published yet, because it can still change
	 * without a command, for example while it waits for its restored value.
	 *
	 * @param state the entity
	 * @return True when the state must not be published yet
	 */
	boolean isHolding(EntityState<?> state);
}
