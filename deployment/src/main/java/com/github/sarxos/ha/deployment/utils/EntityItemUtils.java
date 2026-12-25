package com.github.sarxos.ha.deployment.utils;

import java.lang.reflect.Modifier;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Reducer;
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

	/**
	 * Tells whether the entity is the state of a reducer. The state is an entity of the device,
	 * but it has its own rules, and Home Assistant does not see it.
	 *
	 * @param entity the entity
	 * @return True for the entity of a method declared with {@link Reducer}
	 */
	public static boolean isReducer(final EntityBuildItem entity) {
		return entity.kind() == EntityKind.REDUCER;
	}

	/**
	 * Tells whether the entity is read-only: a Home Assistant {@code sensor} or
	 * {@code binary_sensor}. Only such an entity can be a method, and only such an entity has a
	 * policy ({@code @Sampling} or {@code @Computing}).
	 *
	 * @param entity the entity
	 * @return True for entities declared with {@link Sensor} or {@link BinarySensor}
	 */
	public static boolean isReadOnlyEntity(final EntityBuildItem entity) {

		final var kind = entity.kind();

		return kind == EntityKind.SENSOR || kind == EntityKind.BINARY_SENSOR;
	}

	/**
	 * Tells whether the method of a method entity has no parameters. A generated invoker calls it
	 * without arguments.
	 *
	 * @param entity the method entity
	 * @return True when the method has no parameters
	 */
	public static boolean isNoArgMethod(final EntityBuildItem entity) {

		final var method = entity.method();
		final var parameters = method.parametersCount();

		return parameters == 0;
	}

	/**
	 * Tells whether the method of a method entity is not private. ArC refuses to create an
	 * invoker for a private method.
	 *
	 * @param entity the method entity
	 * @return True when the method is not private
	 */
	public static boolean isAccessible(final EntityBuildItem entity) {

		final var method = entity.method();
		final var flags = method.flags();
		final var hidden = Modifier.isPrivate(flags);

		return !hidden;
	}
}
