package com.github.sarxos.ha.examples.lamp;

/**
 * Hardware that switches the lamp. A real implementation would drive a GPIO pin. Keeping the
 * hardware behind an interface lets the example run, and be tested, on any computer.
 *
 * @author Bartosz Firyn (sarxos)
 * @see SimulatedRelay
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
