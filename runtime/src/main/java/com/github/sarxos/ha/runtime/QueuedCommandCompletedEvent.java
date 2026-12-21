package com.github.sarxos.ha.runtime;

import com.github.sarxos.ha.api.EntityAddress;


/**
 * Event - a command that waited until its device was ready has its final result. When the command
 * came, its transport got only {@link CommandResult.Queued}. This event tells the transport what
 * happened to the command later, so the transport can answer the user.
 * <p>
 * Fired synchronously under the registry lock. Observers must not wait for IO.
 *
 * @param address address of the entity, always with its device
 * @param source transport identifier, for example {@code mqtt}
 * @param result final result, accepted or rejected
 * @author Bartosz Firyn (sarxos)
 */
public record QueuedCommandCompletedEvent(
	EntityAddress address,
	String source,
	CommandResult result) {}
