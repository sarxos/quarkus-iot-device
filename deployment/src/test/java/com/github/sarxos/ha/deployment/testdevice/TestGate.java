package com.github.sarxos.ha.deployment.testdevice;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;


/**
 * Device of the WebSocket endpoint tests - a gate that a browser could open, so access to it matters.
 */
@HaDevice(name = "Gate")
public class TestGate {

	/**
	 * Whether the gate is open, a switch.
	 */
	@Switch(name = "Open")
	State<Boolean> open;
}
