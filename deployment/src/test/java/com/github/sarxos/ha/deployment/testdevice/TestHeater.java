package com.github.sarxos.ha.deployment.testdevice;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;


/**
 * A heater with a switch and a number entity, for the restore tests. Only the number entity is
 * restored from the broker. The retained state of the switch also comes on the state topics, but
 * it is not restored.
 *
 * @author Bartosz Firyn (sarxos)
 */
@HaDevice(
	id = TestHeater.ID,
	name = "Heater")
public class TestHeater {

	/**
	 * Device identifier.
	 */
	public static final String ID = "heater";

	/**
	 * Identifier of the power switch.
	 */
	public static final String POWER = "power";

	/**
	 * Identifier of the power level entity.
	 */
	public static final String LEVEL = "level";

	/**
	 * Power switch. ON means the heater heats.
	 */
	@Switch(name = "Power")
	State<Boolean> power;

	/**
	 * Power level in percent. Starts at 50.
	 */
	@Numeric(
		name = "Level",
		max = 100,
		initial = 50)
	State<Double> level;
}
