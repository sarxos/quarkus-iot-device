package com.github.sarxos.ha.examples.helloswitch;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;


/**
 * The smallest device that Home Assistant can control. It has one switch and nothing behind it, no
 * hardware and no code that reacts to it. The value of the field is all there is.
 */
@HaDevice(
	name = "Hello switch!",
	manufacturer = "sarxos",
	model = "HS-1")
public class HelloSwitch {

	/**
	 * Whether the party is on. Home Assistant shows it as a switch. The framework creates the
	 * {@link State} and changes its value when a command comes, so there is nothing to assign here.
	 */
	@Switch(
		name = "Party mode",
		icon = "mdi:party-popper")
	State<Boolean> partyMode;
}
