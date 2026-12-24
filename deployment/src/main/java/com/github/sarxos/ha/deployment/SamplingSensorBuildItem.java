package com.github.sarxos.ha.deployment;

import org.jboss.jandex.MethodInfo;

import io.quarkus.builder.item.MultiBuildItem;


/**
 * A sensor method that the framework can call - a {@code @Sensor} or {@code @BinarySensor} method
 * with {@code @Sampling} and a valid period, without parameters and not private. It is the input of the ArC Invoker API.
 *
 * @author Bartosz Firyn (sarxos)
 */
public final class SamplingSensorBuildItem extends MultiBuildItem {

	private final EntityBuildItem entity;

	/**
	 * Creates the build item.
	 *
	 * @param entity the sensor entity declared by a method
	 */
	public SamplingSensorBuildItem(final EntityBuildItem entity) {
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
