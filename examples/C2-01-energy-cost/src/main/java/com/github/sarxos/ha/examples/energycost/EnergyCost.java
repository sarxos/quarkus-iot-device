package com.github.sarxos.ha.examples.energycost;

import static com.github.sarxos.ha.api.NumericMode.SLIDER;
import static java.lang.Math.round;

import com.github.sarxos.ha.api.Computing;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;


/**
 * A calculator of the energy cost. You set three numbers in Home Assistant, and the device computes
 * the fourth. It has no hardware, it only shows how one entity follows others.
 */
@HaDevice(
	name = "Energy Cost",
	manufacturer = "sarxos",
	model = "EC-1")
public class EnergyCost {

	private static final double DAYS_IN_MONTH = 30;
	private static final double WATTS_IN_KILOWATT = 1000;

	/**
	 * Power of the thing whose cost you want to know, for example an old fridge or a heater.
	 */
	@Numeric(
		name = "Power",
		unit = "W",
		min = 0,
		max = 5000,
		step = 10,
		initial = 100,
		icon = "mdi:flash")
	State<Integer> power;

	/**
	 * How long it works every day.
	 */
	@Numeric(
		name = "Hours per day",
		unit = "h",
		min = 0,
		max = 24,
		step = 0.5,
		initial = 8,
		mode = SLIDER,
		icon = "mdi:clock-outline")
	State<Double> hoursPerDay;

	/**
	 * Price of one kilowatt-hour from your energy bill.
	 */
	@Numeric(
		name = "Energy price",
		unit = "EUR/kWh",
		min = 0,
		max = 2,
		step = 0.01,
		initial = 0.3,
		icon = "mdi:cash")
	State<Double> energyPrice;

	/**
	 * Computes the cost of one month. The framework calls this method after each change of a value
	 * that the method reads, and publishes the result. It finds these values by itself, so there is
	 * no list of them anywhere.
	 *
	 * @return Cost of 30 days, rounded to two decimal places
	 */
	@Computing
	@Sensor(
		name = "Monthly cost",
		unit = "EUR",
		icon = "mdi:cash-multiple")
	double monthlyCost() {

		final var kilowatts = power.get() / WATTS_IN_KILOWATT;
		final var hours = hoursPerDay.get() * DAYS_IN_MONTH;
		final var energy = kilowatts * hours;
		final var cost = energy * energyPrice.get();

		return round(cost * 100) / 100.0;
	}
}
