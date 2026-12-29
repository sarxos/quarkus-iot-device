package com.github.sarxos.ha.examples.weatherstation;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import com.github.sarxos.ha.api.TimeService;
import com.github.sarxos.ha.examples.weatherstation.Forecast.Current;

import io.quarkus.logging.Log;
import io.quarkus.scheduler.Scheduled;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Keeps the last known weather in memory. The network is slow and can fail, so the device never
 * waits for it. The scheduler asks the service in the background, and the device reads only what
 * is already here.
 */
@Singleton
public class Weather {

	/**
	 * The weather together with the time when we got it. Both are in one object, so a reader never
	 * sees new weather with an old time.
	 *
	 * @param current the weather
	 * @param readAt when we got it
	 */
	private record Reading(Current current, Instant readAt) {}

	@Inject
	WeatherReader reader;

	@Inject
	TimeService time;

	@ConfigProperty(name = "weather.max-age")
	Duration maxAge;

	/**
	 * The last reading, null until the first one. The scheduler writes it on its own thread and the
	 * device reads it on another, so the field is volatile.
	 */
	private volatile Reading last;

	/**
	 * Asks the service for the weather. Quarkus calls it at start, and then every
	 * {@code weather.refresh}. A failure is not the end of the world. The last weather stays, and
	 * the next call can succeed.
	 */
	@Scheduled(every = "{weather.refresh}")
	void refresh() {
		try {
			final var current = reader.read();
			final var now = time.now();
			last = new Reading(current, now);
			Log.debugf("Got new weather - %s", current);
		} catch (final RuntimeException e) {
			Log.warnf("Could not read the weather, the last one stays - %s", e.getMessage());
		}
	}

	/**
	 * Returns the last known weather.
	 *
	 * @return The weather, empty before the first successful read
	 */
	public Optional<Current> current() {
		return Optional
			.ofNullable(last)
			.map(Reading::current);
	}

	/**
	 * Checks whether the weather is too old to trust it.
	 *
	 * @return True when the last successful read was too long ago, or there was none
	 */
	public boolean isOutdated() {

		final var reading = last;

		if (reading == null) {
			return true;
		}

		final var age = Duration.between(reading.readAt(), time.now());

		return age.compareTo(maxAge) > 0;
	}

	/**
	 * Returns the last known temperature.
	 *
	 * @return Temperature in degrees Celsius, null when not known yet
	 */
	public Double temperature() {
		return current()
			.map(Current::temperature)
			.orElse(null);
	}

	/**
	 * Returns the last known humidity.
	 *
	 * @return Relative humidity in percent, null when not known yet
	 */
	public Integer humidity() {
		return current()
			.map(Current::humidity)
			.orElse(null);
	}

	/**
	 * Returns the last known speed of the wind.
	 *
	 * @return Wind speed in kilometres per hour, null when not known yet
	 */
	public Double windSpeed() {
		return current()
			.map(Current::windSpeed)
			.orElse(null);
	}

	/**
	 * Returns the last known air pressure.
	 *
	 * @return Pressure at sea level in hectopascals, null when not known yet
	 */
	public Double pressure() {
		return current()
			.map(Current::pressure)
			.orElse(null);
	}
}
