package com.github.sarxos.ha.examples.weatherstation;

import com.fasterxml.jackson.annotation.JsonProperty;


/**
 * The weather as the web page gets it, in JSON. A value is null when it is not known yet.
 *
 * @param temperature temperature in degrees Celsius
 * @param humidity relative humidity in percent
 * @param windSpeed wind speed in kilometres per hour
 * @param pressure air pressure in hectopascals
 * @param isOutdated whether the values are too old to trust them
 */
public record WeatherDto(
	@JsonProperty("temperature") Double temperature,
	@JsonProperty("humidity") Integer humidity,
	@JsonProperty("wind_speed") Double windSpeed,
	@JsonProperty("pressure") Double pressure,
	@JsonProperty("outdated") boolean isOutdated) {
}
