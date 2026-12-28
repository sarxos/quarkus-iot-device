package com.github.sarxos.ha.examples.leak;

import com.github.sarxos.ha.api.BinarySensor;
import static com.github.sarxos.ha.api.BinarySensorDeviceClass.MOISTURE;
import static org.apache.commons.lang3.BooleanUtils.isTrue;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Source;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.api.Transient;

import jakarta.validation.constraints.AssertTrue;


/**
 * Example 4: a water leak guard. A moisture probe on the floor detects a leak, and a motorised
 * valve cuts the water supply.
 * <p>
 * This example is about safety. The application closes the valve as soon as a leak is detected,
 * and a constraint on the device refuses to open it again while the leak lasts. It does not
 * matter who asks - Home Assistant, the web UI or an automation.
 *
 * @see LeakController
 */
@HaDevice(
	id = "leak_guardian",
	name = "Leak Guardian",
	manufacturer = "Megazord Corp.",
	model = "EX-004-LG")
public class LeakGuard {

	private static final boolean CLOSED = false;

	/**
	 * Whether the probe is wet. Home Assistant displays ON as "Wet" for the moisture device class.
	 * The framework reads the probe every second. CDI selects the probe, the simulator or real
	 * hardware.
	 */
	@Sampling(every = "1s")
	@BinarySensor(
		name = "Leak",
		deviceClass = MOISTURE)
	State<Boolean> leak = Source.of(MoistureProbe::isWet);

	/**
	 * Water supply valve, ON means open. A switch gets back its value after a restart by default,
	 * but this one is {@link Transient}. It starts OFF after each restart, so the water stays
	 * closed until a human opens it. For a valve that is the safe default.
	 */
	@Transient(why = "The valve must stay closed after a restart until a human checks for a leak")
	@Switch(name = "Water supply")
	State<Boolean> waterSupply;

	/**
	 * Checks that the water supply is closed during a leak. Package private, because Quarkus
	 * rejects constraints on private getters.
	 *
	 * @return True when there is no leak or the water supply is closed
	 */
	@AssertTrue(
		message = """
			Water supply must stay closed while a leak is detected. \
			Remove the water and dry the leak probe, then open the water supply again.""")
	boolean isClosedDuringLeak() {

		// The framework also checks this rule at start, before the first read of the probe. The leak
		// has no value then.

		final var leaking = isTrue(leak.get());

		if (!leaking) {
			return true;
		}

		final var open = waterSupply.get();

		return !open;
	}

	/**
	 * Closes the water supply valve.
	 */
	void closeWaterSupply() {
		waterSupply.set(CLOSED);
	}
}
