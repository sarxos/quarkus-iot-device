package com.github.sarxos.ha.api;

/**
 * Subset of Home Assistant sensor device classes. The device class decides the icon and the units
 * Home Assistant accepts for the sensor.
 *
 * @author Bartosz Firyn (sarxos)
 */
public enum SensorDeviceClass {

	/**
	 * No device class, the attribute is omitted.
	 */
	NONE,

	/**
	 * Electric current, for example in A.
	 */
	CURRENT,

	/**
	 * Data size, for example in kB.
	 */
	DATA_SIZE,

	/**
	 * Distance, for example in cm.
	 */
	DISTANCE,

	/**
	 * Duration, for example in s.
	 */
	DURATION,

	/**
	 * Energy, for example in kWh.
	 */
	ENERGY,

	/**
	 * Relative humidity in %.
	 */
	HUMIDITY,

	/**
	 * Power, for example in W.
	 */
	POWER,

	/**
	 * Pressure, for example in hPa.
	 */
	PRESSURE,

	/**
	 * Signal strength, for example in dBm.
	 */
	SIGNAL_STRENGTH,

	/**
	 * Temperature, for example in degrees.
	 */
	TEMPERATURE,

	/**
	 * Voltage, for example in V.
	 */
	VOLTAGE,

	/**
	 * Volume of a flow or a change, for example in L.
	 */
	VOLUME,

	/**
	 * Volume stored in a container, for example in L.
	 */
	VOLUME_STORAGE,

	/**
	 * Water consumption, for example in L.
	 */
	WATER;
}
