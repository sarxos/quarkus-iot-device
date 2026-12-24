package com.github.sarxos.ha.deployment;

import org.jboss.jandex.MethodInfo;

import io.quarkus.builder.item.MultiBuildItem;


/**
 * A computed sensor - a {@code @Sensor} or {@code @BinarySensor} method with {@code @Computing},
 * without parameters and not private. The framework calculates its value from other entities. It is the input of the ArC
 * Invoker API.
 *
 * @author Bartosz Firyn (sarxos)
 */
public final class ComputedSensorBuildItem extends MultiBuildItem {

	private final EntityBuildItem entity;

	/**
	 * Creates the build item.
	 *
	 * @param entity the sensor entity declared by a method
	 */
	public ComputedSensorBuildItem(final EntityBuildItem entity) {
		this.entity = entity;
	}

	/**
	 * Returns the sensor entity.
	 *
	 * @return Sensor entity
	 */
	public EntityBuildItem entity() {
		return entity;
	}

	/**
	 * Returns the sensor method.
	 *
	 * @return Sensor method
	 */
	public MethodInfo method() {
		return entity.method();
	}
}
