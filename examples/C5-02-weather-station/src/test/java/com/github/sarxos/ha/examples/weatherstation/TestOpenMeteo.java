package com.github.sarxos.ha.examples.weatherstation;

import org.eclipse.microprofile.rest.client.inject.RestClient;

import com.github.sarxos.ha.examples.weatherstation.Forecast.Current;

import io.quarkus.test.Mock;
import jakarta.inject.Singleton;


/**
 * Weather service for tests. It replaces the real client, so the tests need no network and know
 * what the weather is.
 */
@Mock
@RestClient
@Singleton
public class TestOpenMeteo implements OpenMeteo {

	private volatile Current weather = new Current(7.5, 81, 14.4, 1012.3);
	private volatile int calls;

	@Override
	public Forecast current(final double latitude, final double longitude) {

		calls++;

		if (weather == null) {
			throw new IllegalStateException("The weather service does not answer");
		}

		return new Forecast(weather);
	}

	/**
	 * Sets the weather that the service gives.
	 *
	 * @param temperature the temperature in degrees Celsius
	 */
	void setTemperature(final double temperature) {
		weather = new Current(temperature, 81, 14.4, 1012.3);
	}

	/**
	 * Makes the service fail from now on, and forgets the calls so far.
	 */
	void fail() {
		weather = null;
		calls = 0;
	}

	/**
	 * Returns how many times the application asked since the service began to fail.
	 *
	 * @return Number of calls
	 */
	int calls() {
		return calls;
	}
}
