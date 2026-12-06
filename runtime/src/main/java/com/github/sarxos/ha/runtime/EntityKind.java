package com.github.sarxos.ha.runtime;

import static com.github.sarxos.ha.runtime.EntityKind.Access.READONLY;
import static com.github.sarxos.ha.runtime.EntityKind.Access.WRITABLE;

import java.util.List;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.Switch;


/**
 * Kinds of entities, with the Home Assistant component each maps to.
 *
 * @author Bartosz Firyn (sarxos)
 */
public enum EntityKind {

	/**
	 * Read-only measurement, declared with {@link Sensor}.
	 */
	SENSOR(
		"sensor",
		READONLY,
		Double.class,
		Integer.class,
		Long.class,
		String.class),

	/**
	 * Read-only ON/OFF state, declared with {@link BinarySensor}.
	 */
	BINARY_SENSOR(
		"binary_sensor",
		READONLY,
		Boolean.class),

	/**
	 * Controllable ON/OFF state, declared with {@link Switch}.
	 */
	SWITCH(
		"switch",
		WRITABLE,
		Boolean.class),

	/**
	 * Controllable number, declared with {@link Numeric}.
	 */
	NUMERIC(
		"number",
		WRITABLE,
		Double.class,
		Integer.class,
		Long.class);

	private final String component;
	private final Access access;
	private final List<Class<?>> valueTypes;

	EntityKind(final String component, final Access access, final Class<?>... valueTypes) {
		this.component = component;
		this.access = access;
		this.valueTypes = List.of(valueTypes);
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
	 * Returns the value types an entity of this kind may have, as in {@code State<Double>}.
	 *
	 * @return Accepted value types
	 */
	public List<Class<?>> valueTypes() {
		return valueTypes;
	}

	/**
	 * Tells whether an entity of this kind may have values of the given type.
	 *
	 * @param typeName fully qualified name of the value type, for example {@code java.lang.Double}
	 * @return True when the type is one of {@link #valueTypes()}
	 */
	public boolean accepts(final String typeName) {
		return valueTypes
			.stream()
			.map(Class::getName)
			.anyMatch(typeName::equals);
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
