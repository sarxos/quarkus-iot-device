package com.github.sarxos.ha.runtime;

/**
 * The result of a message given to a {@link DeviceBehavior} - the behavior for the next message of
 * the device, and the result for the sender of the message.
 *
 * @param next the behavior for the next message, the same one when the phase does not change
 * @param result the result for the sender
 * @author Bartosz Firyn (sarxos)
 */
record Transition(
	DeviceBehavior next,
	CommandResult result) {

	/**
	 * Keeps the current behavior.
	 *
	 * @param current the current behavior
	 * @param result the result for the sender
	 * @return Transition to the same behavior
	 */
	static Transition stay(final DeviceBehavior current, final CommandResult result) {
		return new Transition(current, result);
	}

	/**
	 * Changes the behavior.
	 *
	 * @param next the behavior for the next message
	 * @param result the result for the sender
	 * @return Transition to the next behavior
	 */
	static Transition become(final DeviceBehavior next, final CommandResult result) {
		return new Transition(next, result);
	}
}
