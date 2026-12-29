package com.github.sarxos.ha.api;

import static org.apache.commons.lang3.StringUtils.lowerCase;

import java.util.Locale;


/**
 * Home Assistant device class of an entity. It says what the entity measures or controls, and Home
 * Assistant decides by it about the icon, the words for the states and the units. Each kind of
 * entity has its own enum with the classes that Home Assistant accepts for it.
 */
public sealed interface DeviceClass
	permits SensorDeviceClass, BinarySensorDeviceClass, SwitchDeviceClass, NumericDeviceClass {

	/**
	 * Returns the name of the constant.
	 *
	 * @return Constant name, for example {@code TEMPERATURE}
	 */
	String name();

	/**
	 * Returns the identifier of this device class in Home Assistant. It is the name of the constant
	 * in lower case.
	 *
	 * @return Identifier, for example {@code temperature}, or {@code null} for the constant NONE
	 */
	default String id() {

		final var name = name();
		final var isNone = "NONE".equals(name);

		if (isNone) {
			return null;
		}

		return lowerCase(name, Locale.ROOT);
	}
}
