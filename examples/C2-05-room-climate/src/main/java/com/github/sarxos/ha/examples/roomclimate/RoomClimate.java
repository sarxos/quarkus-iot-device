package com.github.sarxos.ha.examples.roomclimate;

import static com.github.sarxos.ha.api.BinarySensorDeviceClass.PROBLEM;
import static com.github.sarxos.ha.api.SensorDeviceClass.HUMIDITY;
import static com.github.sarxos.ha.api.SensorDeviceClass.TEMPERATURE;
import static com.github.sarxos.ha.api.StateClass.MEASUREMENT;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.Computing;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;


/**
 * Mixin with the climate of a room. A device that implements this interface gets four entities, and
 * the only thing it has to provide is the probe that measures the room.
 * <p>
 * An interface has no fields, so every entity here is a method with a body.
 *
 * @see Bathroom
 * @see Cellar
 */
public interface RoomClimate {

	/**
	 * The highest humidity, in percent, at which mould does not grow yet.
	 */
	double MAX_SAFE_HUMIDITY = 70;

	/**
	 * Returns the probe that measures the room. Every room has its own, so the device has to
	 * provide it. This method has no entity annotation, so it is not an entity.
	 *
	 * @return Probe of the room
	 */
	ClimateProbe climateProbe();

	/**
	 * Reads the temperature from the probe of the room.
	 *
	 * @return Temperature in degrees Celsius
	 */
	@Sampling(every = "10s")
	@Sensor(
		name = "Temperature",
		unit = "°C",
		deviceClass = TEMPERATURE,
		stateClass = MEASUREMENT)
	default double temperature() {
		return climateProbe().temperature();
	}

	/**
	 * Reads the humidity from the probe of the room.
	 *
	 * @return Relative humidity in percent
	 */
	@Sampling(every = "10s")
	@Sensor(
		name = "Humidity",
		unit = "%",
		deviceClass = HUMIDITY,
		stateClass = MEASUREMENT)
	default double humidity() {
		return climateProbe().humidity();
	}

	/**
	 * Computes the dew point, the temperature at which water from the air settles on walls and
	 * windows. The formula is a simple approximation, good enough for the humid air of a room.
	 * <p>
	 * The calls of {@link #temperature()} and {@link #humidity()} return the last values of these
	 * entities, and do not read the probe again.
	 *
	 * @return Dew point in degrees Celsius
	 */
	@Computing
	@Sensor(
		name = "Dew point",
		unit = "°C",
		deviceClass = TEMPERATURE,
		stateClass = MEASUREMENT)
	default double dewPoint() {

		final var dryness = 100 - humidity();
		final var dewPoint = temperature() - dryness / 5;

		return Math.round(dewPoint * 10) / 10.0;
	}

	/**
	 * Checks whether the air is so humid that mould can grow.
	 *
	 * @return True when the humidity is above {@value #MAX_SAFE_HUMIDITY} percent
	 */
	@Computing
	@BinarySensor(
		name = "Mould risk",
		deviceClass = PROBLEM)
	default boolean mouldRisk() {
		return humidity() > MAX_SAFE_HUMIDITY;
	}
}
