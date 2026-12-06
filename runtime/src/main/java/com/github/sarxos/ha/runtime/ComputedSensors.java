package com.github.sarxos.ha.runtime;

import java.util.List;

import com.github.sarxos.ha.api.EntityAddress;

import jakarta.enterprise.invoke.Invoker;


/**
 * Computed sensors of all devices with their invokers. A computed sensor is a sensor method without
 * a period. The framework calculates its value from other entities. The extension creates the
 * invokers at build time with the ArC Invoker API, so the framework calls the methods without
 * reflection. ArC creates this object as a synthetic bean with {@link ComputedSensorsCreator}.
 *
 * @author Bartosz Firyn (sarxos)
 * @param sensors the computed sensors, in the order of the entities
 */
public record ComputedSensors(List<ComputedSensor> sensors) {

	/**
	 * Creates the object with a copy of the sensor list.
	 *
	 * @param sensors the computed sensors
	 */
	public ComputedSensors {
		sensors = List.copyOf(sensors);
	}

	/**
	 * One computed sensor.
	 *
	 * @param address device identifier and entity identifier, the method name in snake case
	 * @param invoker calls the method on the device bean, which the invoker looks up itself
	 */
	public record ComputedSensor(EntityAddress address, Invoker<Object, Object> invoker) {}
}
