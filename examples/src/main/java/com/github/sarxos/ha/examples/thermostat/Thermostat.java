package com.github.sarxos.ha.examples.thermostat;

import com.github.sarxos.ha.api.BinarySensor;
import static com.github.sarxos.ha.api.BinarySensorDeviceClass.RUNNING;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import static com.github.sarxos.ha.api.NumericMode.SLIDER;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import static com.github.sarxos.ha.api.SensorDeviceClass.TEMPERATURE;
import com.github.sarxos.ha.api.Source;
import com.github.sarxos.ha.api.State;
import static com.github.sarxos.ha.api.StateClass.MEASUREMENT;
import com.github.sarxos.ha.api.Switch;

import jakarta.validation.constraints.AssertTrue;


/**
 * Example 3: a room thermostat with two set points, configurable from Home Assistant.
 * <p>
 * The device mixes all four entity kinds:
 * <ul>
 * <li>a {@link Sensor} with the measured temperature,</li>
 * <li>{@link Numeric} set points and hysteresis that Home Assistant may change,</li>
 * <li>a {@link Switch} choosing between the comfort and the eco set point,</li>
 * <li>a {@link BinarySensor} telling whether the heater runs, decided only by the application.</li>
 * </ul>
 * The rule that eco must be colder than comfort spans two entities, so a range on one of them is
 * not enough. It is a Bean Validation constraint on the whole device instead. Every command is
 * applied tentatively, then the device is validated. When any constraint fails, the command is
 * rolled back and rejected.
 *
 * @author Bartosz Firyn (sarxos)
 * @see ThermostatController
 */
@HaDevice(
	id = Thermostat.ID,
	name = "Thermostat",
	manufacturer = "Kachinka Ltd",
	model = "KCH-EX-3")
public class Thermostat {

	/**
	 * Device identifier, also used to tell this device's changes from those of other devices.
	 */
	public static final String ID = "thermostat";

	/**
	 * Measured room temperature. The framework reads the {@link Thermometer} every second. CDI
	 * selects it, the simulator or real hardware.
	 */
	@Sampling(every = "1s")
	@Sensor(
		name = "Temperature",
		unit = "°C",
		deviceClass = TEMPERATURE,
		stateClass = MEASUREMENT)
	State<Double> temperature = Source.of(Thermometer::read);

	/**
	 * Temperature kept when the eco mode is off.
	 */
	@Numeric(
		name = "Comfort temperature",
		unit = "°C",
		min = 5,
		max = 30,
		step = 0.5,
		initial = 21,
		mode = SLIDER)
	State<Double> comfortTemperature;

	/**
	 * Temperature kept when the eco mode is on, for example at night.
	 */
	@Numeric(
		name = "Eco temperature",
		unit = "°C",
		min = 5,
		max = 30,
		step = 0.5,
		initial = 17,
		mode = SLIDER)
	State<Double> ecoTemperature;

	/**
	 * How far the temperature may drift from the set point before the heater changes state. It
	 * stops the heater from switching on and off every few seconds around the set point.
	 */
	@Numeric(
		name = "Hysteresis",
		unit = "°C",
		min = 0.1,
		max = 2,
		step = 0.1,
		initial = 0.5)
	State<Double> hysteresis;

	/**
	 * Chooses the eco set point instead of the comfort one.
	 */
	@Switch(name = "Eco mode")
	State<Boolean> ecoMode;

	/**
	 * Whether the heater runs. Read-only for Home Assistant, only {@link ThermostatController}
	 * decides it.
	 */
	@BinarySensor(
		name = "Heating",
		deviceClass = RUNNING)
	State<Boolean> heating;

	/**
	 * Checks that the eco set point is colder than the comfort one. Package private, because
	 * Quarkus rejects constraints on private getters.
	 *
	 * @return True when eco is below comfort
	 */
	@AssertTrue(
		message = """
			Eco temperature must be lower than comfort temperature. \
			Set eco temperature below comfort temperature or raise comfort temperature first.""")
	boolean isEcoBelowComfort() {

		final var eco = ecoTemperature.get();
		final var comfort = comfortTemperature.get();

		return eco < comfort;
	}
}
