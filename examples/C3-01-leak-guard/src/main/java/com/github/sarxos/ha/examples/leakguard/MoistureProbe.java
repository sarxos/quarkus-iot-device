package com.github.sarxos.ha.examples.leakguard;

/**
 * Hardware that detects water on the floor, for example two electrodes on a GPIO input.
 *
 * @see MoistureProbeSim
 */
public interface MoistureProbe {

	/**
	 * Indicates whether the probe is wet.
	 *
	 * @return True when water touches the probe
	 */
	boolean isWet();
}
