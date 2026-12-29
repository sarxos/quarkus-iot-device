package com.github.sarxos.ha.examples.diagnostics;

import com.github.sarxos.ha.api.Diagnostics;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;


/**
 * A smart plug with one switch of its own. The other two entities, {@code uptime} and
 * {@code free_memory}, come from the {@link Diagnostics} interface. They show in Home Assistant
 * that the application works and has enough memory.
 */
@HaDevice(
	name = "Smart plug",
	manufacturer = "sarxos",
	model = "SP-1")
public class SmartPlug implements Diagnostics {

	/**
	 * Whether the plug gives power. There is no real plug behind it, so the switch changes only its
	 * own value.
	 */
	@Switch(
		name = "Power",
		icon = "mdi:power-socket-eu")
	State<Boolean> power;
}
