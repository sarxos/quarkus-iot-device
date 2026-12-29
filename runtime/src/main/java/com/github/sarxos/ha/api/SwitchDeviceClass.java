package com.github.sarxos.ha.api;

/**
 * Home Assistant device classes of switches. The device class decides the icon of the switch.
 * <p>
 * The classes are a copy of the list in Home Assistant 2026.12.3. Home Assistant adds new ones from
 * time to time, so this copy needs a refresh now and then. The list is {@code SwitchDeviceClass} in
 * {@code homeassistant/components/switch/const.py} in the
 * <a href="https://github.com/home-assistant/core">home-assistant/core</a> repository.
 */
public enum SwitchDeviceClass implements DeviceClass {

	/**
	 * No device class, the attribute is omitted.
	 */
	NONE,

	/**
	 * Switch of a power outlet.
	 */
	OUTLET,

	/**
	 * Any other switch.
	 */
	SWITCH;
}
