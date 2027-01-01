package com.github.sarxos.ha.utils;

import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Reducer;
import com.github.sarxos.ha.runtime.EntityDescriptor;
import com.github.sarxos.ha.runtime.EntityKind;
import com.github.sarxos.ha.runtime.EntityState;


/**
 * Predicates on entities, meant to be used as method references in streams.
 */
public final class EntityUtils {

	private EntityUtils() {
		// Utility class with static methods only, never instantiated.
	}

	/**
	 * Checks whether the entity is a Home Assistant {@code number}.
	 *
	 * @param state the entity
	 * @return True for entities declared with {@link Numeric}
	 */
	public static boolean isNumericEntity(final EntityState<?> state) {
		return isNumericEntity(state.descriptor());
	}

	/**
	 * Checks whether the described entity is a Home Assistant {@code number}.
	 *
	 * @param descriptor the entity descriptor
	 * @return True for entities declared with {@link Numeric}
	 */
	public static boolean isNumericEntity(final EntityDescriptor descriptor) {
		return descriptor.kind() == EntityKind.NUMERIC;
	}

	/**
	 * Checks whether the entity gets back its value from before a restart.
	 *
	 * @param state the entity
	 * @return True for switches, numbers and reducer states that come back
	 * @see EntityDescriptor#isPersistent()
	 */
	public static boolean isPersistentEntity(final EntityState<?> state) {
		return state
			.descriptor()
			.isPersistent();
	}

	/**
	 * Checks whether the entity is the state of a reducer.
	 *
	 * @param state the entity
	 * @return True for the entity of a method with {@link Reducer}
	 */
	public static boolean isReducerEntity(final EntityState<?> state) {
		return state
			.descriptor()
			.isReducer();
	}

	/**
	 * Checks whether the framework reads the value of the entity from a source, for example from a
	 * probe.
	 *
	 * @param state the entity
	 * @return True for sampling entities and sampling sensor methods
	 * @see EntityDescriptor#isSampling()
	 */
	public static boolean isSamplingEntity(final EntityState<?> state) {
		return state
			.descriptor()
			.isSampling();
	}

	/**
	 * Checks whether Home Assistant may send commands to the entity.
	 *
	 * @param state the entity
	 * @return True for switches and numbers
	 */
	public static boolean isWritableEntity(final EntityState<?> state) {
		return isWritableEntity(state.descriptor());
	}

	/**
	 * Checks whether Home Assistant may send commands to the described entity.
	 *
	 * @param descriptor the entity descriptor
	 * @return True for switches and numbers
	 */
	public static boolean isWritableEntity(final EntityDescriptor descriptor) {
		return descriptor
			.kind()
			.writable();
	}
}
