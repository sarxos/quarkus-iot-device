package com.github.sarxos.ha.runtime;

import java.util.Map;

import com.github.sarxos.ha.runtime.DeviceMessage.SetValue;


/**
 * Interface for {@link DeviceRegistry} operations that a {@link DeviceBehavior} can use. The
 * {@link DeviceRegistry} calls the behavior under its lock, so these operations run under the lock
 * too, and the behavior does not see the lock.
 * 
 * @author Bartosz Firyn (sarxos)
 */
interface DeviceContext {

	/**
	 * Sets the value of an entity at once - parses, range checks and validates the whole device.
	 * Computed sensors are settled before the method returns, so the next order sees their new
	 * values. A rejected order gets a warning in the log.
	 *
	 * @param order the order
	 * @return Accepted, or rejected with a reason
	 */
	CommandResult execute(final SetValue order);

	/**
	 * Tells the transports the final result of an order that waited in a queue. The transport that
	 * sent the order knows only that it waits.
	 *
	 * @param order the order
	 * @param result accepted or rejected
	 */
	void complete(final SetValue order, final CommandResult result);

	/**
	 * Restores values of entities, all together. Each value is parsed and range checked alone. Then
	 * all values are assigned, and each device is validated once, so all values take effect, or
	 * none of them does.
	 *
	 * @param values values in wire format by entity
	 * @return Accepted when all values took effect, rejected with a reason when none did
	 */
	CommandResult restore(final Map<EntityState<?>, String> values);
}
