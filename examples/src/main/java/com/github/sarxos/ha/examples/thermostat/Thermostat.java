package com.github.sarxos.ha.examples.thermostat;

import static com.github.sarxos.ha.api.BinarySensorDeviceClass.RUNNING;
import static com.github.sarxos.ha.api.NumericMode.SLIDER;
import static com.github.sarxos.ha.api.StateClass.MEASUREMENT;
import static com.github.sarxos.ha.examples.thermostat.ThermostatMeta.Entities.COMFORT_TEMPERATURE;
import static com.github.sarxos.ha.examples.thermostat.ThermostatMeta.Entities.ECO_MODE;
import static com.github.sarxos.ha.examples.thermostat.ThermostatMeta.Entities.ECO_TEMPERATURE;
import static com.github.sarxos.ha.examples.thermostat.ThermostatMeta.Entities.HYSTERESIS;
import static com.github.sarxos.ha.examples.thermostat.ThermostatMeta.Entities.TEMPERATURE;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.Entity;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Reducer;
import com.github.sarxos.ha.api.Reducer.When;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.SensorDeviceClass;
import com.github.sarxos.ha.api.Source;
import com.github.sarxos.ha.api.State;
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
 * <li>a {@link BinarySensor} telling whether the heater runs, decided only by the reducer.</li>
 * </ul>
 * The logic is a {@link Reducer}: the next {@link Heater} state from the current one and the
 * inputs. The framework calls it after each change of an input and sets {@code heating} from the
 * state, so the device has no controller.
 * The rule that eco must be colder than comfort spans two entities, so a range on one of them is
 * not enough. It is a Bean Validation constraint on the whole device instead. Every command is
 * applied tentatively, then the device is validated. When any constraint fails, the command is
 * rolled back and rejected.
 *
 * @author Bartosz Firyn (sarxos)
 * @see Heater
 */
@HaDevice(
	id = "thermostat",
	name = "Thermostat",
	manufacturer = "Kachinka Ltd",
	model = "KCH-EX-3")
public class Thermostat {

	/**
	 * Measured room temperature. The framework reads the {@link Thermometer} every second. CDI
	 * selects it, the simulator or real hardware.
	 */
	@Sampling(every = "1s")
	@Sensor(
		name = "Temperature",
		unit = "°C",
		deviceClass = SensorDeviceClass.TEMPERATURE,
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
	 * Whether the heater runs. Read-only for Home Assistant. It is on while the reducer is in the
	 * {@link Heater.Heating} state.
	 */
	@BinarySensor(
		name = "Heating",
		deviceClass = RUNNING)
	@When(Heater.Heating.class)
	State<Boolean> heating;

	/**
	 * Decides the next state of the heater. The set point is the eco one when the eco mode is on.
	 * All inputs are primitive, so the framework waits with the first step until the thermometer
	 * gives the first temperature.
	 *
	 * @param heater the current state of the heater
	 * @param temperature measured temperature
	 * @param comfort temperature kept when the eco mode is off
	 * @param eco temperature kept when the eco mode is on
	 * @param hysteresis allowed drift from the set point
	 * @param ecoMode whether the eco mode is on
	 * @return The next state of the heater
	 */
	@Reducer(
		name = "Heater state",
		initial = Heater.Idle.class)
	Heater heaterState(
			final Heater heater,
			@Entity(TEMPERATURE) final double temperature,
			@Entity(COMFORT_TEMPERATURE) final double comfort,
			@Entity(ECO_TEMPERATURE) final double eco,
			@Entity(HYSTERESIS) final double hysteresis,
			@Entity(ECO_MODE) final boolean ecoMode) {

		final var setpoint = ecoMode ? eco : comfort;

		return heater.next(temperature, setpoint, hysteresis);
	}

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
