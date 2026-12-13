package com.github.sarxos.ha.deployment.testdevice;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.State;

import jakarta.validation.constraints.AssertTrue;


/**
 * A gauge whose validation method throws for one value, like a rule with a bug. For the tests of
 * a validation that fails with an exception.
 *
 * @author Bartosz Firyn (sarxos)
 */
@HaDevice(
	id = TestGauge.ID,
	name = "Gauge")
public class TestGauge {

	/**
	 * Device identifier.
	 */
	public static final String ID = "gauge";

	/**
	 * Identifier of the level entity.
	 */
	public static final String LEVEL = "level";

	/**
	 * The level for which the validation method throws.
	 */
	public static final double BROKEN = 13;

	/**
	 * Level in percent. Starts at 10.
	 */
	@Numeric(
		name = "Level",
		max = 100,
		initial = 10)
	State<Double> level;

	/**
	 * Throws for {@link #BROKEN}, like a rule with a bug.
	 *
	 * @return True for all other values
	 */
	@AssertTrue(message = "Level must be valid.")
	boolean isLevelValid() {

		if (level.get() == BROKEN) {
			throw new IllegalStateException("The rule failed");
		}

		return true;
	}
}
