package com.github.sarxos.ha.examples.leak;

import static com.github.sarxos.ha.api.BinarySensorDeviceClass.MOISTURE;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;

import io.quarkus.runtime.Startup;
import jakarta.inject.Singleton;
import jakarta.validation.constraints.AssertTrue;


/**
 * Example 4: a water leak guard. A moisture probe on the floor detects a leak, and a motorised
 * valve cuts the water supply.
 * <p>
 * This example is about safety. The application closes the valve as soon as a leak is detected,
 * and a constraint on the device refuses to open it again while the leak lasts. It does not
 * matter who asks - Home Assistant, the web UI or an automation.
 *
 * @author Bartosz Firyn (sarxos)
 * @see LeakController
 */
@Startup
@Singleton
@HaDevice(
	id = "leak_guard",
	name = "Leak guard",
	manufacturer = "ha-examples",
	model = "Example 4")
public class LeakGuard {

	private static final boolean CLOSED = false;

	/**
	 * Whether the probe is wet. Home Assistant displays ON as "Wet" for the moisture device class.
	 */
	@BinarySensor(
		name = "Leak",
		deviceClass = MOISTURE)
	State<Boolean> leak;

	/**
	 * Water supply valve, ON means open. A switch starts OFF and, unlike a number, is not restored
	 * from the broker, so after a restart the water stays closed until a person opens it. For a
	 * valve that is the safe default.
	 */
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

		final var leaking = leak.get();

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
