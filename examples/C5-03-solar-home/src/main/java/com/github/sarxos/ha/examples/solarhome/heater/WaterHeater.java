package com.github.sarxos.ha.examples.solarhome.heater;

import static com.github.sarxos.ha.api.BinarySensorDeviceClass.RUNNING;
import static com.github.sarxos.ha.api.NumericMode.SLIDER;
import static com.github.sarxos.ha.api.SensorDeviceClass.POWER;
import static com.github.sarxos.ha.api.SensorDeviceClass.TEMPERATURE;
import static com.github.sarxos.ha.api.StateClass.MEASUREMENT;
import static org.apache.commons.lang3.BooleanUtils.isTrue;

import java.time.Instant;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.Entity;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Reducer;
import com.github.sarxos.ha.api.Reducer.When;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.Source;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.examples.solarhome.energy.EnergyManager;

import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;


/**
 * Water heater that works only on free solar energy. It asks the {@link EnergyManager} how much
 * power is left, and does not know anything about the panels or the battery.
 *
 * @see Heating
 */
@HaDevice(
	name = "Water Heater",
	manufacturer = "sarxos",
	model = "SH-WH")
public class WaterHeater {

	private static final double NO_POWER = 0;

	@Inject
	Boiler boiler;

	/**
	 * Temperature of the water in the tank.
	 */
	@Sampling(every = "5s")
	@Sensor(
		name = "Water temperature",
		unit = "°C",
		deviceClass = TEMPERATURE,
		stateClass = MEASUREMENT)
	State<Double> waterTemperature = Source.of(Boiler::temperature);

	/**
	 * Solar power that the heater may take.
	 */
	@Sampling(every = "5s")
	@Sensor(
		name = "Surplus",
		unit = "W",
		deviceClass = POWER,
		stateClass = MEASUREMENT)
	State<Double> surplus = Source.of(EnergyManager::surplus);

	/**
	 * Temperature at which the heater stops.
	 */
	@Numeric(
		name = "Target temperature",
		unit = "°C",
		min = 40,
		max = 70,
		initial = 55,
		mode = SLIDER)
	State<Double> targetTemperature;

	/**
	 * ON while the heater warms the water.
	 */
	@BinarySensor(
		name = "Heating",
		deviceClass = RUNNING)
	@When(Heating.On.class)
	State<Boolean> heating;

	/**
	 * Computes what the heater does next.
	 *
	 * @param heating the current state
	 * @param surplus the solar power that the heater may take
	 * @param temperature the temperature of the water
	 * @param target the temperature that we want
	 * @param now the current time
	 * @return The next state
	 */
	@Reducer(
		name = "Heater state",
		initial = Heating.Off.class)
	Heating heaterState(
			final Heating heating,
			@Entity(WaterHeaterMeta.Entities.SURPLUS) final double surplus,
			@Entity(WaterHeaterMeta.Entities.WATER_TEMPERATURE) final double temperature,
			@Entity(WaterHeaterMeta.Entities.TARGET_TEMPERATURE) final double target,
			final Instant now) {

		final var hasEnergy = surplus >= Boiler.POWER;

		return heating.next(hasEnergy, temperature, target, now);
	}

	/**
	 * Switches the real heater when the state changes.
	 *
	 * @param change the change of the heating
	 */
	void onHeating(@Observes @Entity(WaterHeaterMeta.Entities.HEATING) final Changed<Boolean> change) {

		final var isHeating = isTrue(change.newValue());

		if (isHeating) {
			boiler.switchOn();
		} else {
			boiler.switchOff();
		}
	}

	/**
	 * Returns the power that the heater takes now, for the other parts of the application.
	 *
	 * @return Power in watts
	 */
	public double currentPower() {
		final var isHeating = isTrue(heating.get());
		return isHeating ? Boiler.POWER : NO_POWER;
	}
}
