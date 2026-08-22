package com.github.sarxos.ha.runtime;

/**
 * Outcome of a command sent by a transport to {@link DeviceRegistry}.
 *
 * @author Bartosz Firyn (sarxos)
 */
public sealed interface CommandResult {

	/**
	 * The command took effect. The entity value may still be unchanged, when the command repeated
	 * the current value.
	 */
	record Accepted() implements CommandResult {}

	/**
	 * The command was refused and the entity value is unchanged.
	 *
	 * @param reason human readable reason, for logs and for the sender
	 */
	record Rejected(String reason) implements CommandResult {}

	/**
	 * Creates a result of an accepted command.
	 *
	 * @return Accepted result
	 */
	static CommandResult accepted() {
		return new Accepted();
	}

	/**
	 * Creates a result of a rejected command.
	 *
	 * @param reason human readable reason
	 * @return Rejected result
	 */
	static CommandResult rejected(final String reason) {
		return new Rejected(reason);
	}
}
