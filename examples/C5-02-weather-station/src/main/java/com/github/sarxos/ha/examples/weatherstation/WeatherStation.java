package com.github.sarxos.ha.examples.weatherstation;

import static com.github.sarxos.ha.api.BinarySensorDeviceClass.PROBLEM;
import static com.github.sarxos.ha.api.SensorDeviceClass.HUMIDITY;
import static com.github.sarxos.ha.api.SensorDeviceClass.PRESSURE;
import static com.github.sarxos.ha.api.SensorDeviceClass.TEMPERATURE;
import static com.github.sarxos.ha.api.StateClass.MEASUREMENT;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.Computing;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.Source;
import com.github.sarxos.ha.api.State;


/**
 * A weather station without any hardware. The data comes from the internet, but the device looks
 * the same as one with real sensors. It reads the {@link Weather} bean and does not know what is
 * behind it.
 */
@HaDevice(
	name = "Weather Station",
	manufacturer = "sarxos",
	model = "WS-1")
public class WeatherStation {

	private static final double FREEZING_POINT = 0;

	/**
	 * Temperature of the air.
	 */
	@Sampling(every = "10s")
	@Sensor(
		name = "Temperature",
		unit = "°C",
		deviceClass = TEMPERATURE,
		stateClass = MEASUREMENT)
	State<Double> temperature = Source.of(Weather::temperature);

	/**
	 * Relative humidity of the air.
	 */
	@Sampling(every = "10s")
	@Sensor(
		name = "Humidity",
		unit = "%",
		deviceClass = HUMIDITY,
		stateClass = MEASUREMENT)
	State<Integer> humidity = Source.of(Weather::humidity);

	/**
	 * Speed of the wind.
	 */
	@Sampling(every = "10s")
	@Sensor(
		name = "Wind speed",
		unit = "km/h",
		stateClass = MEASUREMENT,
		icon = "mdi:weather-windy")
	State<Double> windSpeed = Source.of(Weather::windSpeed);

	/**
	 * Air pressure at sea level.
	 */
	@Sampling(every = "10s")
	@Sensor(
		name = "Pressure",
		unit = "hPa",
		deviceClass = PRESSURE,
		stateClass = MEASUREMENT)
	State<Double> pressure = Source.of(Weather::pressure);

	/**
	 * ON when the values above are too old, for example when the internet does not work.
	 */
	@Sampling(every = "10s")
	@BinarySensor(
		name = "Outdated",
		deviceClass = PROBLEM)
	State<Boolean> outdated = Source.of(Weather::isOutdated);

	/**
	 * Warns that water can freeze, so it is time to cover the plants.
	 *
	 * @return True when the temperature is known and not above zero
	 */
	@Computing
	@BinarySensor(
		name = "Frost",
		icon = "mdi:snowflake-alert")
	boolean frost() {
		final var current = temperature.get();
		return current != null && current <= FREEZING_POINT;
	}
}
