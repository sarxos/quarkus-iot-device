package com.github.sarxos.ha.examples.weatherstation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;


/**
 * The application starts without the internet. We ask for the first weather often, and when it comes,
 * the usual refresh is enough.
 */
class WeatherRetryTest {

	private final TestOpenMeteo service = new TestOpenMeteo();

	private final Weather weather = new Weather();

	@Test
	void test_asksAgainOnlyUntilFirstWeather() {

		weather.reader = new WeatherReader();
		weather.reader.service = service;
		weather.time = Instant::now;

		service.fail();
		weather.refresh();

		assertThat(weather.current()).isEmpty();

		service.setTemperature(7.5);
		weather.retry();

		assertThat(weather.temperature()).isEqualTo(7.5);

		// The weather is here, so there is no reason to ask again before the next refresh.

		service.setTemperature(9);
		weather.retry();

		assertThat(weather.temperature()).isEqualTo(7.5);
	}
}
