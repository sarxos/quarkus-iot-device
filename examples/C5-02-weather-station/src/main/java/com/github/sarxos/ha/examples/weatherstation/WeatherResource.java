package com.github.sarxos.ha.examples.weatherstation;

import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;


/**
 * REST endpoint for the web page. An application with a device is still a normal Quarkus
 * application, so it can have any endpoint you need.
 */
@Path("/weather")
public class WeatherResource {

	@Inject
	Weather weather;

	/**
	 * Returns the last known weather.
	 *
	 * @return The weather for the web page
	 */
	@GET
	public WeatherDto weather() {
		return new WeatherDto(
			weather.temperature(),
			weather.humidity(),
			weather.windSpeed(),
			weather.pressure(),
			weather.isOutdated());
	}
}
