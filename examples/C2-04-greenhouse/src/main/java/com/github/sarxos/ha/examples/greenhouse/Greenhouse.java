package com.github.sarxos.ha.examples.greenhouse;

import static com.github.sarxos.ha.api.NumericMode.SLIDER;
import static com.github.sarxos.ha.api.SensorDeviceClass.TEMPERATURE;
import static com.github.sarxos.ha.api.StateClass.MEASUREMENT;
import static com.github.sarxos.ha.examples.greenhouse.GreenhouseMeta.Entities.AIR_TEMPERATURE;
import static com.github.sarxos.ha.examples.greenhouse.GreenhouseMeta.Entities.MAX_TEMPERATURE;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.Entity;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.api.Transient;

import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;


/**
 * A greenhouse with a fan. The air temperature is a sensor method. The framework calls
 * it every 30 seconds and publishes the result, so no code writes the value.
 * <p>
 * A sensor method fits a value that can be read at any moment, like a thermometer. A
 * {@link State} field fits a value that comes with an event, like a leak or a command.
 * <p>
 * The logic is small, so it stays in the device class, next to the entities it uses. Longer logic
 * reads better in a separate controller class.
 */
@HaDevice(
	id = "greenhouse",
	name = "Greenhouse",
	manufacturer = "Megazord Corp.",
	model = "EX-005-GH")
public class Greenhouse {

	@Inject
	AirThermometer thermometer;

	/**
	 * The fan. ON means it blows hot air out. The device turns it ON and OFF from the air
	 * temperature, no human sets it, so the fan is {@link Transient}. It starts OFF after a
	 * restart, and the next temperature reading turns it ON again when the air is too hot.
	 */
	@Transient
	@Switch(name = "Fan")
	State<Boolean> fan;

	/**
	 * Temperature above which the fan runs. Set in Home Assistant.
	 */
	@Numeric(
		name = "Max temperature",
		unit = "°C",
		min = 15,
		max = 40,
		step = 0.5,
		initial = 28,
		mode = SLIDER)
	State<Double> maxTemperature;

	/**
	 * Air temperature, read from the thermometer every 30 seconds. The method name gives the
	 * entity identifier {@code air_temperature}, and its return type the value type, here
	 * {@link Double}.
	 *
	 * @return Temperature in degrees Celsius, or null before the first reading
	 */
	@Sampling(every = "30s")
	@Sensor(
		name = "Air temperature",
		unit = "°C",
		deviceClass = TEMPERATURE,
		stateClass = MEASUREMENT)
	Double airTemperature() {
		return thermometer.read();
	}

	/**
	 * Controls the fan when the air gets warmer or colder. A sensor method fires {@link Changed}
	 * like a field, so this observer does not know where the value comes from.
	 *
	 * @param change the change of the {@code air_temperature} entity
	 */
	void onAirTemperature(@Observes @Entity(AIR_TEMPERATURE) final Changed<Double> change) {
		controlFan();
	}

	/**
	 * Controls the fan when somebody sets a new maximum. Without it, the fan would wait for the
	 * next change of the air temperature, which may not come for a long time.
	 *
	 * @param change the change of the {@code max_temperature} entity
	 */
	void onMaxTemperature(@Observes @Entity(MAX_TEMPERATURE) final Changed<Double> change) {
		controlFan();
	}

	/**
	 * Runs the fan above the maximum temperature and stops it at or below. Calling the sensor method
	 * gives the last reading, it does not read the thermometer again.
	 */
	private void controlFan() {

		final var temperature = airTemperature();

		// The value is null until the first reading.

		if (temperature == null) {
			return;
		}

		final var max = maxTemperature.get();
		final var isHot = temperature > max;

		fan.set(isHot);
	}
}
