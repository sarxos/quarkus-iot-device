package com.github.sarxos.ha.api;

/**
 * Subset of Home Assistant binary sensor device classes. The device class decides the icon and the
 * words Home Assistant uses for the ON and OFF states.
 */
public enum BinarySensorDeviceClass {

	/**
	 * No device class, the attribute is omitted.
	 */
	NONE,

	/**
	 * ON means the battery is low, OFF means its level is normal. Easy to get wrong, because ON is
	 * the bad state here. Home Assistant displays it as a battery icon in the list of devices, when
	 * the device has no sensor with {@link SensorDeviceClass#BATTERY}.
	 */
	BATTERY,

	/**
	 * ON means charging, OFF means not charging. It changes the battery icon in the list of devices
	 * to a charging one, when the device also has a sensor with {@link SensorDeviceClass#BATTERY}.
	 */
	BATTERY_CHARGING,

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
