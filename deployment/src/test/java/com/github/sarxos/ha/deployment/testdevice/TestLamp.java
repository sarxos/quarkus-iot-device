package com.github.sarxos.ha.deployment.testdevice;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.State;


/**
 * A lamp with one number entity, for the restore tests. It gets all its values with one retained
 * value, so it is restored at once. The application takes the retained values one after the
 * other. Thus when the lamp is restored, a retained value sent before it is already taken, and a
 * test can wait for the lamp instead of a fixed time.
 */
@HaDevice(
	id = TestLamp.ID,
	name = "Lamp")
public class TestLamp {

	/**
	 * Device identifier.
	 */
	public static final String ID = "lamp";

	/**
	 * Identifier of the brightness entity.
	 */
	public static final String BRIGHTNESS = "brightness";

	/**
	 * Brightness in percent. Starts at 50.
	 */
	@Numeric(
		name = "Brightness",
		max = 100,
		initial = 50)
	State<Double> brightness;
}
