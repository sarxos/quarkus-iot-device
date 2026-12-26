package com.github.sarxos.ha.api;

/**
 * Home Assistant {@code mode} of a number entity, which decides how the value is edited.
 */
public enum NumericMode {

	/**
	 * Home Assistant chooses between a box and a slider.
	 */
	AUTO,

	/**
	 * Input box.
	 */
	BOX,

	/**
	 * Slider.
	 */
	SLIDER;
}
