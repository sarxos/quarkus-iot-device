package com.github.sarxos.ha.runtime;

import java.util.List;


/**
 * Event - a device got ready after it restored its values, and its entities have their final
 * values. Transports publish the states of all entities of the device, also of those whose values
 * did not change, because the states were held back while the device restored.
 * <p>
 * Fired synchronously under the registry lock. Observers must not wait for IO.
 *
 * @param deviceId device identifier
 * @param entities all entities of the device
 * @author Bartosz Firyn (sarxos)
 */
public record DeviceReadyEvent(
	String deviceId,
	List<EntityState<?>> entities) {}
