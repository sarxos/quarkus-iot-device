package com.github.sarxos.ha.runtime;

import static com.github.sarxos.ha.runtime.EntityKind.Access.READONLY;
import static com.github.sarxos.ha.runtime.EntityKind.Access.WRITABLE;


/**
 * Kinds of entities, with the Home Assistant component each maps to.
 *
 * @author Bartosz Firyn (sarxos)
 */
public enum EntityKind {

	/**
	 * Read-only measurement, declared with {@link com.github.sarxos.ha.api.Sensor}.
	 */
	SENSOR("sensor", READONLY),

	/**
	 * Read-only ON/OFF state, declared with {@link com.github.sarxos.ha.api.BinarySensor}.
	 */
	BINARY_SENSOR("binary_sensor", READONLY),

	/**
	 * Controllable ON/OFF state, declared with {@link com.github.sarxos.ha.api.Switch}.
	 */
	SWITCH("switch", WRITABLE),

	/**
	 * Controllable number, declared with {@link com.github.sarxos.ha.api.Numeric}.
	 */
	NUMERIC("number", WRITABLE);

	private final String component;
	private final Access access;

	EntityKind(final String component, final Access access) {
		this.component = component;
		this.access = access;
	}

	/**
	 * Returns the Home Assistant component name, used in discovery topics.
	 *
	 * @return Component name, for example {@code binary_sensor}
	 */
	public String component() {
		return component;
	}

	/**
	 * Tells whether Home Assistant may send commands to this kind of entity.
	 *
	 * @return True for switches and numbers
	 */
	public boolean writable() {
		return access == WRITABLE;
	}

	/**
	 * What Home Assistant may do with an entity.
	 */
	enum Access {

		/**
		 * Home Assistant only reads the entity.
		 */
		READONLY,

		/**
		 * Home Assistant may also send commands to the entity.
		 */
		WRITABLE;
	}
}
