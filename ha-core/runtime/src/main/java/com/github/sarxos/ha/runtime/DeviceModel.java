package com.github.sarxos.ha.runtime;

import java.util.List;


/**
 * Device model computed at build time - descriptors of all entities of all devices. It is a
 * synthetic singleton bean. A static init service, defined by the extension, creates it from the
 * data the extension found in the index.
 *
 * @author Bartosz Firyn (sarxos)
 * @param entities descriptors of all entities of all devices
 */
public record DeviceModel(List<EntityDescriptor> entities) {

	/**
	 * Creates the model with an unmodifiable copy of the descriptors.
	 *
	 * @param entities descriptors of all entities of all devices
	 */
	public DeviceModel {
		entities = List.copyOf(entities);
	}

	/**
	 * Finds the descriptor of one entity of a device.
	 *
	 * @param beanClass class of the device bean
	 * @param entityId entity identifier
	 * @return Entity descriptor
	 * @throws IllegalStateException when the build did not find such an entity
	 */
	public EntityDescriptor entity(final Class<?> beanClass, final String entityId) {
		return entities
			.stream()
			.filter(entity -> isEntityOf(entity, beanClass, entityId))
			.findFirst()
			.orElseThrow(() -> unknownEntity(beanClass, entityId));
	}

	private static boolean isEntityOf(final EntityDescriptor entity, final Class<?> beanClass, final String entityId) {

		final var device = entity.device();
		final var deviceClass = device.beanClass();

		if (deviceClass != beanClass) {
			return false;
		}

		final var id = entity.id();

		return id.equals(entityId);
	}

	private static IllegalStateException unknownEntity(final Class<?> beanClass, final String entityId) {

		final var device = beanClass.getName();

		return new IllegalStateException("""
			Entity %s of device %s is not in the model built by the extension. \
			Check that the extension runs, for example that ha-core-deployment is on the build path.\
			""".formatted(entityId, device));
	}
}
