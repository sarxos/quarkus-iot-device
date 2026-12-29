package com.github.sarxos.ha.examples.freezeralarm;

import static com.github.sarxos.ha.api.BinarySensorDeviceClass.PROBLEM;
import static com.github.sarxos.ha.api.SensorDeviceClass.TEMPERATURE;
import static com.github.sarxos.ha.api.StateClass.MEASUREMENT;
import static org.apache.commons.lang3.BooleanUtils.isTrue;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.Computing;
import com.github.sarxos.ha.api.Diagnostics;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.Source;
import com.github.sarxos.ha.api.State;


/**
 * Raises an alarm when the freezer is too warm. A broken probe raises it too. Otherwise the last
 * good temperature would stay in Home Assistant, and everything would look fine while the food
 * melts.
 * <p>
 * The {@link Diagnostics} mixin adds two more sensors, {@code uptime} and {@code free_memory}. They
 * show that the application itself is alive.
 */
@HaDevice(
	name = "Freezer Alarm",
	manufacturer = "sarxos",
	model = "FA-1")
public class FreezerAlarm implements Diagnostics {

	/**
	 * Temperature in the freezer. When the probe throws an exception, the framework writes a
	 * warning to the log and keeps the last value.
	 */
	@Sampling(every = "10s")
	@Sensor(
		name = "Temperature",
		unit = "°C",
		deviceClass = TEMPERATURE,
		stateClass = MEASUREMENT)
	State<Double> temperature = Source.of(FreezerProbe::temperature);

	/**
	 * Whether the probe answers. It is the only sign that the temperature above is old.
	 */
	@Sampling(every = "10s")
	@BinarySensor(
		name = "Probe failure",
		deviceClass = PROBLEM)
	State<Boolean> probeFailure = Source.of(FreezerAlarm::isBroken);

	/**
	 * The highest temperature that is still safe for the food.
	 */
	@Numeric(
		name = "Max temperature",
		unit = "°C",
		min = -30,
		max = 0,
		step = 0.5,
		initial = -15)
	State<Double> maxTemperature;

	/**
	 * Computes the alarm. Automations in Home Assistant need only this one entity.
	 *
	 * @return True when the freezer is too warm, or when nobody knows how warm it is
	 */
	@Computing
	@BinarySensor(
		name = "Alarm",
		deviceClass = PROBLEM)
	boolean alarm() {
		return isTrue(probeFailure.get()) || isTooWarm();
	}

	private boolean isTooWarm() {

		final var current = temperature.get();

		// The temperature is null until the first reading.

		if (current == null) {
			return false;
		}

		return current > maxTemperature.get();
	}

	private static boolean isBroken(final FreezerProbe probe) {
		return !probe.isConnected();
	}
}
