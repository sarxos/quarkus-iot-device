package com.github.sarxos.ha.utils;

import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Reducer.When;
import com.github.sarxos.ha.api.Transient;
import com.github.sarxos.ha.runtime.EntityDescriptor;
import com.github.sarxos.ha.runtime.EntityKind;
import com.github.sarxos.ha.runtime.EntityState;


/**
 * Predicates on entities, meant to be used as method references in streams.
 *
 * @author Bartosz Firyn (sarxos)
 */
public final class EntityUtils {

	private EntityUtils() {
		// Utility class with static methods only, never instantiated.
	}

	/**
	 * Tells whether the entity is a Home Assistant {@code number}.
	 *
	 * @param state the entity
	 * @return True for entities declared with {@link Numeric}
	 */
	public static boolean isNumericEntity(final EntityState<?> state) {
		return isNumericEntity(state.descriptor());
	}

	/**
	 * Tells whether the described entity is a Home Assistant {@code number}.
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
	 * @return True for switches and numbers without {@link Transient} and without {@link When}
	 * @see EntityDescriptor#isPersistent()
	 */
	public static boolean isPersistentEntity(final EntityState<?> state) {
		return state
			.descriptor()
			.isPersistent();
	}

	/**
	 * Tells whether Home Assistant may send commands to the entity.
	 *
	 * @param state the entity
	 * @return True for switches and numbers
	 */
	public static boolean isWritableEntity(final EntityState<?> state) {
		return isWritableEntity(state.descriptor());
	}

	/**
	 * Tells whether Home Assistant may send commands to the described entity.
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
