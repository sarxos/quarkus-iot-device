package com.github.sarxos.ha.runtime;

import com.github.sarxos.ha.api.HaDevice;


/**
 * Static description of a device, taken from the {@link HaDevice} annotation on its bean class.
 * Created once per device, when its first entity is injected.
 *
 * @author Bartosz Firyn (sarxos)
 * @param id device identifier, part of topics and unique identifiers
 * @param name human readable name visible in Home Assistant
 * @param manufacturer manufacturer visible in Home Assistant, may be empty
 * @param model model visible in Home Assistant, may be empty
 * @param beanClass class of the device bean, used to look up the instance for validation
 */
public record DeviceDescriptor(
	String id,
	String name,
	String manufacturer,
	String model,
	Class<?> beanClass) {}
