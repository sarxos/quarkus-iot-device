package com.github.sarxos.ha.api;

import java.time.Duration;
import java.time.Instant;

import io.quarkus.scheduler.Scheduled;


/**
 * Passage of time event. Domain code observes ticks instead of declaring its own {@link Scheduled}
 * methods, so tests can drive time deterministically.
 * <p>
 * A tick also comes to a device that is not ready yet, because it waits for the first value of its
 * sensor. An observer that reads a sensor must expect it. {@link State#get()} gives {@code null}
 * then, and a sensor method throws {@link StateUnavailableException}. A {@code set()} works, but
 * its {@link Changed} waits until the device is ready.
 * <p>
 * The framework reads the sensors of all devices before the tick comes to the application. When an
 * observer in the application fails, the other observers in the application do not get this tick.
 *
 * @param at time of the tick, from {@link TimeService}
 * @param sequence tick number, starting at 1
 * @param period time between ticks
 */
public record Tick(Instant at, long sequence, Duration period) {

	/**
	 * Checks whether this tick falls on a multiple of the given interval.
	 *
	 * @param interval the interval, rounded down to whole tick periods
	 * @return True on every tick that ends a full interval
	 */
	public boolean every(final Duration interval) {

		final var periodMillis = Math.max(1, period.toMillis());
		final var ticksPerInterval = Math.max(1, interval.toMillis() / periodMillis);

		return sequence % ticksPerInterval == 0;
	}
}
