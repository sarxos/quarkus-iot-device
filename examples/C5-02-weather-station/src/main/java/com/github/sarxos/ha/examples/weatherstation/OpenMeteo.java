package com.github.sarxos.ha.examples.weatherstation;

import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;
import org.jboss.resteasy.reactive.RestQuery;

import io.quarkus.rest.client.reactive.ClientQueryParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;


/**
 * Client of the Open-Meteo weather service. It is only an interface. Quarkus writes the code that
 * sends the request and reads the answer. The address of the service is in application.properties,
 * under the key {@code open-meteo}.
 *
 * @see <a href="https://open-meteo.com/en/docs">Documentation of the service</a>
 */
@RegisterRestClient(configKey = "open-meteo")
@Path("/v1/forecast")
public interface OpenMeteo {

	/**
	 * Asks for the current weather in one place.
	 *
	 * @param latitude the latitude of the place, in degrees
	 * @param longitude the longitude of the place, in degrees
	 * @return The answer of the service
	 */
	@GET
	@ClientQueryParam(
		name = "current",
		value = "temperature_2m,relative_humidity_2m,wind_speed_10m,pressure_msl")
	Forecast current(@RestQuery double latitude, @RestQuery double longitude);
}
