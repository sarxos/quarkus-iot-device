package com.github.sarxos.ha.examples.tankpump;

import java.time.Duration;
import java.time.Instant;

import com.github.sarxos.ha.api.Transient;


/**
 * The states of the pump that empties the tank. The logic is in {@link #next}, a pure function
 * without Quarkus, so a table of cases tests it.
 * <p>
 * The pump starts when the water reaches the upper level and stops at the lower level. The
 * levels are apart, so the pump does not start and stop all the time near one level. A pump that
 * runs too long without bringing the water down is broken, for example it runs dry or its pipe is
 * blocked, so it trips and waits for a human.
 * <p>
 * The state survives a restart of the application, so a tripped pump stays tripped. Only a pump
 * that was running starts again from {@link Off}, and the logic decides anew.
 */
public sealed interface Pump {

	/**
	 * The pump does not run. This is the initial state.
	 */
	record Off() implements Pump {}

	/**
	 * The pump runs.
	 *
	 * @param since when the pump started
	 */
	@Transient(why = "The pump must never start by itself after a power failure")
	record Running(Instant since) implements Pump {

		/**
		 * Checks whether the pump has run for the longest allowed time.
		 *
		 * @param maxRuntime the longest allowed run
		 * @param now the time of the step
		 * @return True when the run is as long as the limit or longer
		 */
		boolean hasRunFor(final Duration maxRuntime, final Instant now) {

			final var end = since.plus(maxRuntime);

			return !now.isBefore(end);
		}
	}

	/**
	 * The pump ran too long and stopped. It stays off until the water goes down to the lower level,
	 * or until a human starts it again.
	 *
	 * @param at when the pump tripped, visible in Home Assistant
	 */
	record Tripped(Instant at) implements Pump {}

	/**
	 * Decides the next state from the water level, the settings and the time.
	 *
	 * @param level the water level, in centimeters
	 * @param upper the level at which the pump starts
	 * @param lower the level at which the pump stops
	 * @param maxRuntime the longest allowed run
	 * @param now the time of the step
	 * @return The next state, this state when nothing changes
	 */
	default Pump next(
		final double level,
		final double upper,
		final double lower,
		final Duration maxRuntime,
		final Instant now) {

		return switch (this) {
			case Off off -> level >= upper ? new Running(now) : off;
			case Running _ when level <= lower -> new Off();
			case Running running when running.hasRunFor(maxRuntime, now) -> new Tripped(now);
			case Running running -> running;
			case Tripped tripped -> level <= lower ? new Off() : tripped;
		};
	}
}
