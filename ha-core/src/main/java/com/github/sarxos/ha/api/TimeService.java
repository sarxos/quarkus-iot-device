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
}
