package com.github.sarxos.ha.runtime;

import com.github.sarxos.ha.api.HaDevice;


/**
 * Static description of a device, taken from the {@link HaDevice} annotation on its bean class. The
 * extension creates it at build time.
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
	Class<?> beanClass) {

	/**
	 * Returns the entity identifier that Home Assistant gives to an entity of this device, for
	 * example {@code switch.beczkochron_01_pump}. Discovery sends it as a hint, so Home Assistant
	 * does not make it from the names, which can change and collide. Home Assistant uses the hint
	 * only when it registers the entity for the first time.
	 *
	 * @param component Home Assistant component, for example {@code switch}
	 * @param entityId identifier of the entity in this device, for example {@code pump}
	 * @return Entity identifier in Home Assistant
	 * @see Names#objectId(String, String)
	 */
	public String homeAssistantId(final String component, final String entityId) {

		final var objectId = Names.objectId(id, entityId);

		return component + "." + objectId;
	}
}
