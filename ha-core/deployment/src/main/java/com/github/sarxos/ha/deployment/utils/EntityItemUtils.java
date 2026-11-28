package com.github.sarxos.ha.deployment.utils;

import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.deployment.EntityBuildItem;
import com.github.sarxos.ha.runtime.EntityKind;


/**
 * Predicates on entity build items, meant to be used as method references in streams.
 *
 * @author Bartosz Firyn (sarxos)
 */
public final class EntityItemUtils {

	private EntityItemUtils() {
		// Utility class with static methods only, never instantiated.
	}

	/**
	 * Tells whether the entity is a Home Assistant {@code number}.
	 *
	 * @param entity the entity
	 * @return True for entities declared with {@link Numeric}
	 */
	public static boolean isNumericEntity(final EntityBuildItem entity) {
		return entity.kind() == EntityKind.NUMERIC;
	}

	/**
	 * Tells whether the entity is a Home Assistant {@code sensor}.
	 *
	 * @param entity the entity
	 * @return True for entities declared with {@link Sensor}
	 */
	public static boolean isSensorEntity(final EntityBuildItem entity) {
		return entity.kind() == EntityKind.SENSOR;
	}
}
