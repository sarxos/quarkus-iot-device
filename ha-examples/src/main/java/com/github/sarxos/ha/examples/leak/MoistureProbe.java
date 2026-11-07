package com.github.sarxos.ha.examples.leak;

/**
 * Hardware that detects water on the floor, for example two electrodes on a GPIO input.
 *
 * @author Bartosz Firyn (sarxos)
 * @see SimulatedMoistureProbe
 */
public interface MoistureProbe {

	/**
	 * Tells whether the probe is wet.
	 *
	 * @return True when water touches the probe
	 */
	boolean isWet();
}
