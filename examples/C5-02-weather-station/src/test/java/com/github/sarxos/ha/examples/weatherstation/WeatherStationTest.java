package com.github.sarxos.ha.examples.weatherstation;

import static com.github.sarxos.ha.examples.weatherstation.WeatherStationMeta.Entities.FROST;
import static com.github.sarxos.ha.examples.weatherstation.WeatherStationMeta.Entities.HUMIDITY;
import static com.github.sarxos.ha.examples.weatherstation.WeatherStationMeta.Entities.OUTDATED;
import static com.github.sarxos.ha.examples.weatherstation.WeatherStationMeta.Entities.PRESSURE;
import static com.github.sarxos.ha.examples.weatherstation.WeatherStationMeta.Entities.TEMPERATURE;
import static com.github.sarxos.ha.examples.weatherstation.WeatherStationMeta.Entities.WIND_SPEED;
import static java.net.http.HttpClient.newHttpClient;
import static java.time.Duration.ofMinutes;
import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;

import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.common.http.TestHTTPResource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;


/**
 * The way of the weather from the service to the entities and to the web page, also when the
 * service does not answer.
 */
@QuarkusTest
class WeatherStationTest {

	@Inject
	DeviceProbe<WeatherStation> probe;

	@Inject
	Weather weather;

	@Inject
	@RestClient
	TestOpenMeteo service;

	@TestHTTPResource("weather")
	URI endpoint;

	@BeforeEach
	void readWeather() {
		service.setTemperature(7.5);
		weather.refresh();
		probe.advance(ofSeconds(10));
	}

	@Test
	void test_showsWeatherFromService() {
		probe
			.expect(TEMPERATURE, 7.5)
			.expect(HUMIDITY, 81)
			.expect(WIND_SPEED, 14.4)
			.expect(PRESSURE, 1012.3)
			.expect(OUTDATED, false)
			.expect(FROST, false);
	}

	@Test
	void test_warnsAboutFrost() {

		service.setTemperature(-0.5);
		weather.refresh();

		probe
			.advance(ofSeconds(10))
			.expect(FROST, true);
	}

	@Test
	void test_keepsLastWeatherWhenServiceFails() {

		service.fail();
		weather.refresh();

		// One read and two more attempts.

		assertThat(service.calls()).isEqualTo(3);

		probe
			.advance(ofMinutes(30))
			.expect(TEMPERATURE, 7.5)
			.expect(OUTDATED, false)
			.advance(ofMinutes(31))
			.expect(TEMPERATURE, 7.5)
			.expect(OUTDATED, true);
	}

	@Test
	void test_givesWeatherToPage() throws IOException, InterruptedException {

		final var request = HttpRequest
			.newBuilder(endpoint)
			.build();

		try (final var client = newHttpClient()) {

			final var response = client.send(request, BodyHandlers.ofString());

			assertThat(response.statusCode()).isEqualTo(200);
			assertThat(response.body()).contains("\"temperature\":7.5", "\"outdated\":false");
		}
	}
}
