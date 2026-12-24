package com.github.sarxos.ha.runtime;

import java.util.List;

import com.github.sarxos.ha.api.EntityAddress;


/**
 * Sampling entities of all devices - fields whose initial value is a
 * {@link com.github.sarxos.ha.api.Source}. The extension finds them at build time in the bytecode
 * of the device constructors. ArC creates this object as a synthetic bean with
 * {@link SamplingEntitiesCreator}.
 *
 * @author Bartosz Firyn (sarxos)
 * @param entities the sampling entities, in the order of the model
 */
public record SamplingEntities(List<SamplingEntity> entities) {

	/**
	 * Creates the object with a copy of the entity list.
	 *
	 * @param entities the sampling entities
	 */
	public SamplingEntities {
		entities = List.copyOf(entities);
	}

	/**
	 * One sampling entity, a field of a device.
	 *
	 * @param address device identifier and entity identifier, the field name in snake case
	 * @param deviceClass name of the device bean class
	 * @param declaringClass name of the class that declares the field, the device class or its
	 *            superclass
	 * @param fieldName name of the field
	 * @param sourceClass name of the type of the bean that gives the values
	 */
	public record SamplingEntity(
		EntityAddress address,
		String deviceClass,
		String declaringClass,
		String fieldName,
		String sourceClass) {}
}
