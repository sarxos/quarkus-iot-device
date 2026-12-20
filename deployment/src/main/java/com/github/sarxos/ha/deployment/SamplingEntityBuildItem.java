package com.github.sarxos.ha.deployment;

import org.jboss.jandex.DotName;
import org.jboss.jandex.FieldInfo;

import io.quarkus.builder.item.MultiBuildItem;


/**
 * An entity field whose initial value is {@code Sample.of(...)}. The framework does not inject
 * such a field. It samples the source bean every period and puts the values into the field.
 *
 * @author Bartosz Firyn (sarxos)
 */
public final class SamplingEntityBuildItem extends MultiBuildItem {

	/**
	 * The entity of the field.
	 */
	private final EntityBuildItem entity;

	/**
	 * Type of the bean that gives the values, the parameter type of the sampler.
	 */
	private final DotName source;

	/**
	 * Creates the build item.
	 *
	 * @param entity the entity of the field
	 * @param source type of the bean that gives the values
	 */
	public SamplingEntityBuildItem(final EntityBuildItem entity, final DotName source) {

		this.entity = entity;
		this.source = source;
	}

	/**
	 * Returns the entity of the field.
	 *
	 * @return Entity
	 */
	public EntityBuildItem entity() {
		return entity;
	}

	/**
	 * Returns the field.
	 *
	 * @return Field
	 */
	public FieldInfo field() {
		return entity.field();
	}

	/**
	 * Returns the type of the bean that gives the values.
	 *
	 * @return Source type, for example {@code MoistureProbe}
	 */
	public DotName source() {
		return source;
	}
}
