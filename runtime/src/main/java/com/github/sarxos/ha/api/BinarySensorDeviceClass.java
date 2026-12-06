package com.github.sarxos.ha.api;

/**
 * Subset of Home Assistant binary sensor device classes. The device class decides the icon and the
 * words Home Assistant uses for the ON and OFF states.
 *
 * @author Bartosz Firyn (sarxos)
 */
public enum BinarySensorDeviceClass {

	/**
	 * No device class, the attribute is omitted.
	 */
	NONE,

	/**
	 * ON means connected, OFF means disconnected.
	 */
	CONNECTIVITY,

	/**
	 * ON means wet, OFF means dry.
	 */
	MOISTURE,

	/**
	 * ON means open, OFF means closed.
	 */
	OPENING,

	/**
	 * ON means power detected, OFF means no power.
	 */
	POWER,

	/**
	 * ON means a problem was detected, OFF means everything is fine.
	 */
	PROBLEM,

	/**
	 * ON means running, OFF means not running.
	 */
	RUNNING,

	/**
	 * ON means unsafe, OFF means safe.
	 */
	SAFETY;
}
