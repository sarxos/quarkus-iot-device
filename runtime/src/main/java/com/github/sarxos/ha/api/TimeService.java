package com.github.sarxos.ha.api;

import java.time.Duration;
import java.time.Instant;


/**
 * The source of time for the framework and devices. Default implementation reads the system clock,
 * and the testkit replaces it with a testing instance.
 *
 * @author Bartosz Firyn (sarxos)
 */
public interface TimeService {

	/**
	 * Returns the current time.
	 *
	 * @return Current instant
	 */
	Instant now();

	/**
	 * Returns the time the given amount from now.
	 *
	 * @param amount how far ahead of now to move time
	 * @return Current instant plus the amount
	 */
	default Instant plus(final Duration amount) {
		return now().plus(amount);
	}

	/**
	 * Returns a monotonic time in nanoseconds, like {@link System#nanoTime()}. Use it only to
	 * measure how long something takes - the difference of two values is the duration. The value
	 * itself has no meaning, and it is not related to {@link #now()}. Unlike {@link #now()}, it
	 * never jumps when the system clock changes.
	 *
	 * @return Monotonic time in nanoseconds
	 */
	default long nanoTime() {
		return System.nanoTime();
	}
}
