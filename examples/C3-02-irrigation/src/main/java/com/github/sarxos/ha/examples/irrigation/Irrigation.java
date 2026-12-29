package com.github.sarxos.ha.examples.irrigation;

import static com.github.sarxos.ha.api.NumericMode.SLIDER;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.api.Transient;

import jakarta.validation.constraints.AssertTrue;


/**
 * Waters the lawn and the vegetables from one pipe. The pressure is enough for one zone only, so
 * the two valves must never be open together. Each of them also closes by itself after the watering
 * time, because a forgotten valve floods the garden.
 *
 * @see IrrigationController
 */
@HaDevice(
	name = "Irrigation",
	manufacturer = "sarxos",
	model = "IR-2")
public class Irrigation {

	private static final boolean CLOSED = false;

	/**
	 * Valve of the lawn. ON means that the water flows.
	 */
	@Transient(why = "Water must not start to flow by itself after a power failure")
	@Switch(
		name = "Lawn",
		icon = "mdi:sprinkler-variant")
	State<Boolean> lawn;

	/**
	 * Valve of the vegetables. ON means that the water flows.
	 */
	@Transient(why = "Water must not start to flow by itself after a power failure")
	@Switch(
		name = "Vegetables",
		icon = "mdi:carrot")
	State<Boolean> vegetables;

	/**
	 * Time after which an open valve closes. It has no zero, so nobody can turn the limit off.
	 */
	@Numeric(
		name = "Watering time",
		unit = "min",
		min = 1,
		max = 60,
		initial = 15,
		mode = SLIDER,
		icon = "mdi:timer-outline")
	State<Integer> wateringTime;

	/**
	 * The rule that keeps the pressure. The framework checks it before each command takes effect.
	 * A command that breaks the rule is refused, and both valves stay as they were.
	 *
	 * @return True when at most one valve is open
	 */
	@AssertTrue(
		message = """
			Only one zone can be watered at a time. \
			Turn the other zone off first.""")
	boolean isOneZoneAtMost() {
		final var isLawnOpen = lawn.get();
		final var isVegetablesOpen = vegetables.get();
		return !(isLawnOpen && isVegetablesOpen);
	}

	/**
	 * Closes the valve of the lawn.
	 */
	void stopLawn() {
		lawn.set(CLOSED);
	}

	/**
	 * Closes the valve of the vegetables.
	 */
	void stopVegetables() {
		vegetables.set(CLOSED);
	}
}
