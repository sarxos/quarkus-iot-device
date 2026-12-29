package com.github.sarxos.ha.examples.roomclimate;

import java.time.Duration;

import com.github.sarxos.ha.api.TimeService;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Simulated probe in a bathroom. Somebody takes a shower every few minutes, so the humidity goes up
 * and down between 50 and 90 percent. The temperature stays the same.
 */
@Singleton
public class BathroomProbeSim implements ClimateProbe {

	/**
	 * Temperature of the bathroom.
	 */
	static final double TEMPERATURE = 23.0;

	/**
	 * Middle of the range of the humidity.
	 */
	static final double AVERAGE_HUMIDITY = 70.0;

	/**
	 * Distance from the middle to the highest and to the lowest humidity.
	 */
	static final double AMPLITUDE = 20.0;

	/**
	 * Time from one shower to the next one.
	 */
	private static final Duration PERIOD = Duration.ofMinutes(5);

	@Inject
	TimeService time;

	/**
	 * Returns the simulated temperature.
	 *
	 * @return Temperature in degrees Celsius
	 */
	@Override
	public double temperature() {
		return TEMPERATURE;
	}

	/**
	 * Returns the simulated humidity, which depends only on the current time.
	 *
	 * @return Humidity in whole percents
	 */
	@Override
	public double humidity() {

		// The position between two showers, from 0 to 1, gives the angle of a sine wave.

		final var seconds = time
			.now()
			.getEpochSecond();
		final var period = PERIOD.toSeconds();
		final var position = (double) (seconds % period) / period;
		final var wave = Math.sin(2 * Math.PI * position);

		return Math.round(AVERAGE_HUMIDITY + AMPLITUDE * wave);
	}
}
