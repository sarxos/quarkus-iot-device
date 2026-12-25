package com.github.sarxos.ha.examples.lamp;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import static com.github.sarxos.ha.api.NumericMode.SLIDER;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.api.Transient;


/**
 * Example 2: a garden lamp switched from Home Assistant, with an optional automatic switch-off.
 * <p>
 * A {@link Switch} is writable. Home Assistant shows a toggle and sends {@code ON} or {@code OFF}
 * when the user flips it. A {@link Numeric} is writable too. Home Assistant shows a slider or an
 * input box and sends a number. The framework parses and checks every command before it changes
 * the field, so {@link LampController} only ever sees valid values.
 *
 * @author Bartosz Firyn (sarxos)
 * @see LampController
 */
@HaDevice(
	id = "garden_lamp",
	name = "Garden Lamp",
	manufacturer = "Megazord Corp.",
	model = "EX-002-GL")
public class GardenLamp {

	private static final boolean ON = true;
	private static final boolean OFF = false;

	/**
	 * The lamp itself. ON means the relay is closed and the lamp is lit. It drives the relay, so it
	 * is {@link Transient} and starts OFF after a restart.
	 */
	@Transient
	@Switch(name = "Lamp")
	State<Boolean> lamp;

	/**
	 * Minutes after which a lit lamp switches itself off. Zero disables the automatic switch-off.
	 */
	@Numeric(
		name = "Auto off",
		unit = "min",
		min = 0,
		max = 240,
		step = 1,
		initial = 0,
		mode = SLIDER)
	State<Integer> autoOff;

	/**
	 * Switches the lamp on. The relay follows, see {@link LampController}.
	 */
	void turnOn() {
		lamp.set(ON);
	}

	/**
	 * Switches the lamp off. The relay follows, see {@link LampController}.
	 */
	void turnOff() {
		lamp.set(OFF);
	}
}
