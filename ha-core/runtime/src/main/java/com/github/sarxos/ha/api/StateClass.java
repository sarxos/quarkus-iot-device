package com.github.sarxos.ha.api;

/**
 * Home Assistant {@code state_class} of a sensor.
 *
 * @author Bartosz Firyn (sarxos)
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
	 * Total amount that can both increase and decrease, for example a net energy meter.
	 */
	TOTAL,

	/**
	 * Total amount that only increases and may reset to zero, for example a pump runtime counter.
	 */
	TOTAL_INCREASING;
}
