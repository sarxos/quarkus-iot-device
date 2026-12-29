package com.github.sarxos.ha.api;

/**
 * Home Assistant {@code state_class} of a sensor.
 */
public enum StateClass {

	/**
	 * No state class, the attribute is omitted.
	 */
	NONE,

	/**
	 * Current value, for example a temperature or a liquid level.
	 */
	MEASUREMENT,

	/**
	 * Current value of an angle in degrees, for example a wind direction. Home Assistant calculates
	 * the mean on a circle, so the mean of 359 and 1 is 0 and not 180.
	 */
	MEASUREMENT_ANGLE,

	/**
	 * Total amount that can both increase and decrease, for example a net energy meter.
	 */
	TOTAL,

	/**
	 * Total amount that only increases and may reset to zero, for example a pump runtime counter.
	 */
	TOTAL_INCREASING;
}
