package com.github.sarxos.ha.api;

/**
 * Home Assistant device classes of binary sensors. The device class decides the icon and the words
 * Home Assistant uses for the ON and OFF states.
 * <p>
 * The classes are a copy of the list in Home Assistant 2026.12.3. Home Assistant adds new ones from
 * time to time, so this copy needs a refresh now and then. The list is {@code BinarySensorDeviceClass}
 * in {@code homeassistant/components/binary_sensor/const.py} in the
 * <a href="https://github.com/home-assistant/core">home-assistant/core</a> repository. The comments
 * there say what ON and OFF mean.
 */
public enum BinarySensorDeviceClass implements DeviceClass {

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
	 * ON means carbon monoxide was detected, OFF means there is none.
	 */
	CARBON_MONOXIDE,

	/**
	 * ON means cold, OFF means a normal temperature.
	 */
	COLD,

	/**
	 * ON means connected, OFF means disconnected.
	 */
	CONNECTIVITY,

	/**
	 * ON means the door is open, OFF means it is closed.
	 */
	DOOR,

	/**
	 * ON means the garage door is open, OFF means it is closed.
	 */
	GARAGE_DOOR,

	/**
	 * ON means gas was detected, OFF means there is none.
	 */
	GAS,

	/**
	 * ON means a break of glass was detected, OFF means there was none.
	 */
	GLASS_BREAK,

	/**
	 * ON means hot, OFF means a normal temperature.
	 */
	HEAT,

	/**
	 * ON means light was detected, OFF means it is dark.
	 */
	LIGHT,

	/**
	 * ON means unlocked, OFF means locked. Easy to get wrong, because ON is the open state here.
	 */
	LOCK,

	/**
	 * ON means wet, OFF means dry.
	 */
	MOISTURE,

	/**
	 * ON means motion was detected, OFF means there is none.
	 */
	MOTION,

	/**
	 * ON means the device moves, OFF means it stands still.
	 */
	MOVING,

	/**
	 * ON means the place is occupied, OFF means it is free.
	 */
	OCCUPANCY,

	/**
	 * ON means open, OFF means closed.
	 */
	OPENING,

	/**
	 * ON means plugged in, OFF means unplugged.
	 */
	PLUG,

	/**
	 * ON means power detected, OFF means no power.
	 */
	POWER,

	/**
	 * ON means at home, OFF means away.
	 */
	PRESENCE,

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
	SAFETY,

	/**
	 * ON means smoke was detected, OFF means there is none.
	 */
	SMOKE,

	/**
	 * ON means sound was detected, OFF means it is quiet.
	 */
	SOUND,

	/**
	 * ON means somebody tampers with the device, OFF means nobody does.
	 */
	TAMPER,

	/**
	 * ON means an update is available, OFF means the device is up to date.
	 */
	UPDATE,

	/**
	 * ON means vibration was detected, OFF means there is none.
	 */
	VIBRATION,

	/**
	 * ON means the window is open, OFF means it is closed.
	 */
	WINDOW;
}
