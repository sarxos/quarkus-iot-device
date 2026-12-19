package com.github.sarxos.ha.runtime;

import com.github.sarxos.ha.api.EntityAddress;


/**
 * Event - a command was rejected, so the value of the entity did not change. Transports show it to
 * the user, for example Home Assistant shows it on the card of the device. The command can come
 * from any transport, also from another one than the transport that shows it.
 * <p>
 * Fired only for a known device, also for an unknown entity of it, because without a device there
 * is no place to show it. Fired synchronously under the registry lock. Observers must not wait for
 * IO.
 *
 * @param address address of the entity, always with its device
 * @param raw the rejected value in wire format
 * @param source transport identifier, for example {@code mqtt}
 * @param reason why the command was rejected
 * @author Bartosz Firyn (sarxos)
 */
public record CommandRejectedEvent(
	EntityAddress address,
	String raw,
	String source,
	String reason) {}
