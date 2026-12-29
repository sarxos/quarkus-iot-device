package com.github.sarxos.ha.examples.hellonumber;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.State;


/**
 * A device with one number that a person sets in Home Assistant. The annotation says which values
 * are allowed, and the framework refuses all others, so the code never has to check them.
 */
@HaDevice(
	name = "Hello number!",
	manufacturer = "sarxos",
	model = "HN-1")
public class HelloNumber {

	/**
	 * How many coffees you had today, from 0 to 10. Ten is a lot, so the device refuses more. After
	 * the first start the value is 1, because nobody writes code before the first coffee.
	 */
	@Numeric(
		name = "Coffees today",
		unit = "cups",
		min = 0,
		max = 10,
		step = 1,
		initial = 1,
		icon = "mdi:coffee")
	State<Integer> coffeesToday;
}
