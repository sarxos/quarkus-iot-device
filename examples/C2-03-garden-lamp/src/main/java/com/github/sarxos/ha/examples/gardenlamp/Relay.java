package com.github.sarxos.ha.examples.gardenlamp;

/**
 * Hardware that switches the lamp. A real implementation would drive a GPIO pin. Keeping the
 * hardware behind an interface lets the example run, and be tested, on any computer.
 *
 * @see RelaySim
 */
public interface Relay {

	/**
	 * Closes the circuit, so the lamp is lit.
	 */
	void close();

	/**
	 * Opens the circuit, so the lamp is dark.
	 */
	void open();
}
