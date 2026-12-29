package com.github.sarxos.ha.examples.washingmachine;

import static com.github.sarxos.ha.api.SensorDeviceClass.POWER;
import static com.github.sarxos.ha.api.StateClass.MEASUREMENT;

import java.time.Duration;
import java.time.Instant;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.Entity;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Reducer;
import com.github.sarxos.ha.api.Reducer.When;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.Source;
import com.github.sarxos.ha.api.State;


/**
 * Makes an old washing machine smart. The only thing we know is the power that it takes from the
 * socket. The reducer turns it into the answer that people want - is the laundry ready?
 *
 * @see Laundry
 */
@HaDevice(
	name = "Washing Machine",
	manufacturer = "sarxos",
	model = "WM-1")
public class WashingMachine {

	/**
	 * Power that the machine takes now.
	 */
	@Sampling(every = "5s")
	@Sensor(
		name = "Power",
		unit = "W",
		deviceClass = POWER,
		stateClass = MEASUREMENT)
	State<Double> power = Source.of(PowerMeter::power);

	/**
	 * Power below which the machine does nothing. Each machine is different, so measure yours.
	 */
	@Numeric(
		name = "Standby power",
		unit = "W",
		min = 1,
		max = 50,
		initial = 5)
	State<Double> standbyPower;

	/**
	 * The longest break in a wash. After a longer one the laundry is ready.
	 */
	@Numeric(
		name = "Longest pause",
		unit = "min",
		min = 1,
		max = 30,
		initial = 3)
	State<Integer> longestPause;

	/**
	 * ON when the laundry waits to be taken out. Use it to send a notification to your phone.
	 */
	@BinarySensor(
		name = "Laundry ready",
		icon = "mdi:washing-machine-alert")
	@When(Laundry.Ready.class)
	State<Boolean> laundryReady;

	/**
	 * Computes the next state of the laundry. The framework calls it when an input changes, and on
	 * each tick, because the method asks for the time.
	 *
	 * @param laundry the current state
	 * @param power the power that the machine takes
	 * @param standbyPower the power below which the machine does nothing
	 * @param longestPause the longest break in a wash, in minutes
	 * @param now the current time
	 * @return The next state
	 */
	@Reducer(
		name = "Laundry state",
		initial = Laundry.Idle.class)
	Laundry laundryState(
			final Laundry laundry,
			@Entity(WashingMachineMeta.Entities.POWER) final double power,
			@Entity(WashingMachineMeta.Entities.STANDBY_POWER) final double standbyPower,
			@Entity(WashingMachineMeta.Entities.LONGEST_PAUSE) final int longestPause,
			final Instant now) {

		final var isWorking = power > standbyPower;
		final var pause = Duration.ofMinutes(longestPause);

		return laundry.next(isWorking, pause, now);
	}
}
