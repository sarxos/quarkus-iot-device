package com.github.sarxos.ha.runtime;

import java.util.List;

import com.github.sarxos.ha.api.EntityAddress;

import jakarta.enterprise.invoke.Invoker;


/**
 * Sensor methods of all devices with their invokers. The extension creates the invokers at build
 * time with the ArC Invoker API, so the framework calls the methods without reflection. ArC
 * creates this object as a synthetic bean with {@link SamplingSensorsCreator}.
 *
 * @author Bartosz Firyn (sarxos)
 * @param sensors the sensor methods, in the order of the entities
 */
public record SamplingSensors(List<SamplingSensor> sensors) {

	/**
	 * Creates the object with a copy of the sensor list.
	 *
	 * @param sensors the sensor methods
	 */
	public SamplingSensors {
		sensors = List.copyOf(sensors);
	}

	/**
	 * One sensor method.
	 *
	 * @param address device identifier and entity identifier, the method name in snake case
	 * @param invoker calls the method on the device bean, which the invoker looks up itself
	 */
	public record SamplingSensor(EntityAddress address, Invoker<Object, Object> invoker) {}
}
