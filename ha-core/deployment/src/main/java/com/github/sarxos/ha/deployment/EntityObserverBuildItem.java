package com.github.sarxos.ha.deployment;

import org.jboss.jandex.MethodParameterInfo;

import com.github.sarxos.ha.api.Entity;

import io.quarkus.builder.item.MultiBuildItem;


/**
 * An observer of the changes of one entity, selected with the {@link Entity} qualifier.
 *
 * @author Bartosz Firyn (sarxos)
 */
public final class EntityObserverBuildItem extends MultiBuildItem {

	private final MethodParameterInfo parameter;
	private final String entityId;

	/**
	 * Creates the build item.
	 *
	 * @param parameter the observed event parameter of the observer method
	 * @param entityId identifier given in the {@link Entity} qualifier
	 */
	public EntityObserverBuildItem(final MethodParameterInfo parameter, final String entityId) {
		this.parameter = parameter;
		this.entityId = entityId;
	}

	/**
	 * Returns the observed event parameter.
	 *
	 * @return Event parameter of the observer method
	 */
	public MethodParameterInfo parameter() {
		return parameter;
	}

	/**
	 * Returns the identifier of the observed entity.
	 *
	 * @return Entity identifier
	 */
	public String entityId() {
		return entityId;
	}
}
