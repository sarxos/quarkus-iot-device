package com.github.sarxos.ha.examples.weatherstation;

import com.fasterxml.jackson.annotation.JsonProperty;


/**
 * Answer of the weather service. The real answer has more fields, and we list only the ones we
 * need.
 *
 * @param current the current weather
 */
public record Forecast(@JsonProperty("current") Current current) {

	/**
	 * The current weather.
	 *
	 * @param temperature temperature 2 metres above the ground, in degrees Celsius
	 * @param humidity relative humidity in percent
	 * @param windSpeed wind speed 10 metres above the ground, in kilometres per hour
	 * @param pressure air pressure at sea level, in hectopascals
	 */
	public record Current(
		@JsonProperty("temperature_2m") double temperature,
		@JsonProperty("relative_humidity_2m") int humidity,
		@JsonProperty("wind_speed_10m") double windSpeed,
		@JsonProperty("pressure_msl") double pressure) {
	}
}
