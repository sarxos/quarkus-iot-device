package com.github.sarxos.ha.examples.weatherstation;

import java.time.temporal.ChronoUnit;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.faulttolerance.Retry;
import org.eclipse.microprofile.faulttolerance.Timeout;
import org.eclipse.microprofile.rest.client.inject.RestClient;

import com.github.sarxos.ha.examples.weatherstation.Forecast.Current;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Reads the weather of our place from the service. The network fails sometimes, so one read makes
 * up to three attempts. It is a separate bean from {@link Weather}, because the annotations of
 * fault tolerance work only when one bean calls another.
 */
@Singleton
public class WeatherReader {

	@Inject
	@RestClient
	OpenMeteo service;

	@ConfigProperty(name = "weather.latitude")
	double latitude;

	@ConfigProperty(name = "weather.longitude")
	double longitude;

	/**
	 * Reads the current weather.
	 *
	 * @return The current weather
	 * @throws RuntimeException when all attempts failed
	 */
	@Retry(
		maxRetries = 2,
		delay = 2,
		delayUnit = ChronoUnit.SECONDS)
	@Timeout(
		value = 10,
		unit = ChronoUnit.SECONDS)
	public Current read() {
		return service
			.current(latitude, longitude)
			.current();
	}
}
