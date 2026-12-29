package com.github.sarxos.ha.examples.washingmachine;

import java.time.Duration;
import java.time.Instant;


/**
 * What happens with the laundry, as seen from the power that the washing machine takes. Each state
 * is a record, so it can carry data, here the times.
 * <p>
 * A washing machine takes little power also in the middle of a wash, for example when the laundry
 * soaks. So low power alone does not mean the end. The state {@link Pausing} waits to see whether
 * the machine goes on.
 */
public sealed interface Laundry {

	/**
	 * Nothing was washed yet.
	 */
	record Idle() implements Laundry {}

	/**
	 * The machine works.
	 *
	 * @param startedAt when the wash started
	 */
	record Washing(Instant startedAt) implements Laundry {}

	/**
	 * The machine takes little power. It is a break in the wash, or its end.
	 *
	 * @param startedAt when the wash started
	 * @param pausedAt when the power dropped
	 */
	record Pausing(Instant startedAt, Instant pausedAt) implements Laundry {

		/**
		 * Checks whether the break is too long to be only a break.
		 *
		 * @param longestPause the longest break in a wash
		 * @param now the current time
		 * @return True when the wash is over
		 */
		boolean isOver(final Duration longestPause, final Instant now) {
			final var end = pausedAt.plus(longestPause);
			return !now.isBefore(end);
		}

		/**
		 * Ends the wash at the moment when the power dropped.
		 *
		 * @return The state of ready laundry
		 */
		Ready toReady() {
			return new Ready(startedAt, pausedAt);
		}
	}

	/**
	 * The laundry is ready.
	 *
	 * @param startedAt when the wash started
	 * @param finishedAt when the machine stopped, which is before we got sure about it
	 */
	record Ready(Instant startedAt, Instant finishedAt) implements Laundry {}

	/**
	 * Computes the next state. All rules of the device are here, in one expression.
	 *
	 * @param isWorking whether the machine takes more power than in standby
	 * @param longestPause the longest break in a wash
	 * @param now the current time
	 * @return The next state, or this one when nothing changes
	 */
	default Laundry next(final boolean isWorking, final Duration longestPause, final Instant now) {
		return switch (this) {
			case Idle _ when isWorking -> new Washing(now);
			case Washing(var startedAt) when !isWorking -> new Pausing(startedAt, now);
			case Pausing(var startedAt, _) when isWorking -> new Washing(startedAt);
			case Pausing pausing when pausing.isOver(longestPause, now) -> pausing.toReady();
			case Ready _ when isWorking -> new Washing(now);
			case Idle idle -> idle;
			case Washing washing -> washing;
			case Pausing pausing -> pausing;
			case Ready ready -> ready;
		};
	}
}
