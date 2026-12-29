package com.github.sarxos.ha.examples.barrelguardian;

import static com.github.sarxos.ha.api.BinarySensorDeviceClass.PROBLEM;
import static com.github.sarxos.ha.api.SensorDeviceClass.DISTANCE;
import static com.github.sarxos.ha.api.StateClass.MEASUREMENT;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.Diagnostics;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.Source;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.api.Transient;

import jakarta.validation.constraints.AssertTrue;


/**
 * Barrel liquid level monitor and pump controller. The {@link Diagnostics} mixin adds the
 * {@code uptime} and {@code free_memory} sensors.
 */
@HaDevice(
	id = "barrel_guardian",
	name = "Barrel Guardian",
	manufacturer = "DIY",
	model = "Barrel Guardian v1")
public class BarrelGuardian implements Diagnostics {

	@Sampling(every = "1s")
	@Sensor(
		name = "Liquid level",
		unit = "cm",
		deviceClass = DISTANCE,
		stateClass = MEASUREMENT)
	State<Double> liquidLevel = Source.of(LevelSensor::read);

	@Transient(why = "The pump must never start by itself after a restart. This is dangerous!")
	@Switch(name = "Pump")
	State<Boolean> pump;

	@BinarySensor(
		name = "Pump failure",
		deviceClass = PROBLEM)
	State<Boolean> pumpTripped;

	@Numeric(
		name = "Max pump time",
		unit = "s",
		min = 1,
		max = 3600,
		initial = 300)
	State<Integer> maxPumpTime;

	@Numeric(
		name = "Upper level",
		unit = "cm",
		min = 0,
		max = 200,
		initial = 80)
	State<Double> upperLevel;

	@Numeric(
		name = "Lower level",
		unit = "cm",
		min = 0,
		max = 200,
		initial = 20)
	State<Double> lowerLevel;

	/**
	 * Checks that the thresholds leave room for hysteresis. Package private, because Quarkus
	 * rejects constraints on private getters.
	 *
	 * @return True when the lower level is below the upper level
	 */
	@AssertTrue(
		message = """
			Lower level must be below upper level. \
			Set lower below upper, or raise upper first.""")
	boolean isThresholdOrdered() {
		return lowerLevel.get() < upperLevel.get();
	}
}
