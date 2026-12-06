package com.github.sarxos.ha.examples.greenhouse;

import java.time.Duration;

import com.github.sarxos.ha.api.TimeService;

import jakarta.annotation.Priority;
import jakarta.enterprise.inject.Reserve;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Simulated greenhouse air. The temperature goes up and down between 18 and 34 degrees once per
 * hour, like a sunny day in fast motion. It is a reserve bean, so a real {@link AirThermometer}
 * bean replaces it.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
@Reserve
@Priority(0)
public class AirThermometerSim implements AirThermometer {

	/**
	 * Middle of the simulated range.
	 */
	static final double AVERAGE = 26.0;

	/**
	 * Distance from the middle to the highest and to the lowest temperature.
	 */
	static final double AMPLITUDE = 8.0;

	private static final Duration DAY = Duration.ofHours(1);

	@Inject
	TimeService time;

	@Override
	public double read() {

		// The position within the simulated day, from 0 to 1, gives the angle of a sine wave.

		final var seconds = time
			.now()
			.getEpochSecond();
		final var dayLength = DAY.toSeconds();
		final var position = (double) (seconds % dayLength) / dayLength;
		final var wave = Math.sin(2 * Math.PI * position);
		final var temperature = AVERAGE + AMPLITUDE * wave;

		return Math.round(temperature * 10.0) / 10.0;
	}
}
