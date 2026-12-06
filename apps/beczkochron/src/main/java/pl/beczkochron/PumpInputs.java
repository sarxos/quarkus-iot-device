package pl.beczkochron;

import java.time.Duration;
import java.time.Instant;


/**
 * Everything {@link PumpLogic} needs to decide, captured at one instant.
 *
 * @author Bartosz Firyn (sarxos)
 * @param level current liquid level
 * @param upper level above which the pump starts
 * @param lower level below which the pump stops
 * @param maxRuntime longest allowed pump runtime
 * @param now current time
 */
public record PumpInputs(double level, double upper, double lower, Duration maxRuntime, Instant now) {

	/**
	 * Returns the time passed since the given instant.
	 *
	 * @param start the instant
	 * @return Time from start to now
	 */
	Duration since(final Instant start) {
		return Duration.between(start, now);
	}

	/**
	 * Tells whether a pump started at the given instant reached the runtime limit.
	 *
	 * @param start when the pump started
	 * @return True when the pump runs for {@link #maxRuntime()} or longer
	 */
	boolean runningTooLong(final Instant start) {

		final var runtime = since(start);

		return runtime.compareTo(maxRuntime) >= 0;
	}
}
