package com.github.sarxos.ha.examples.solarhome.energy;

import java.time.Duration;
import java.time.Instant;

import com.github.sarxos.ha.api.TimeService;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Clock of the simulated house. A whole day takes 20 minutes, so you can see the sunrise and the
 * night without waiting for them. Only the simulators use it. With real hardware the day has its
 * usual length.
 */
@Singleton
public class SimulatedDay {

	private static final Duration LENGTH = Duration.ofMinutes(20);
	private static final double HOURS_IN_DAY = 24;

	@Inject
	TimeService time;

	/**
	 * Measures how many simulated hours passed between two readings of a simulator.
	 */
	public final class Stopwatch {

		private Instant last = time.now();

		private Stopwatch() {
			// Ready, steady, go!
		}

		/**
		 * Returns the time since the previous call and starts to measure again.
		 *
		 * @return Simulated hours since the previous call
		 */
		public double lap() {

			final var now = time.now();
			final var elapsed = Duration.between(last, now);

			last = now;

			return HOURS_IN_DAY * elapsed.toMillis() / LENGTH.toMillis();
		}
	}

	/**
	 * Starts a new stopwatch.
	 *
	 * @return The stopwatch, its first lap begins now
	 */
	public Stopwatch startStopwatch() {
		return new Stopwatch();
	}

	/**
	 * Returns how much of the simulated day has passed. The sun rises at 0 and sets at 0.5.
	 *
	 * @param instant the moment
	 * @return Position in the day, from 0 to 1
	 */
	public static double positionOf(final Instant instant) {
		final var seconds = instant.getEpochSecond() % LENGTH.toSeconds();
		return (double) seconds / LENGTH.toSeconds();
	}
}
