package com.github.sarxos.ha.examples.solarhome.heater;

import java.time.Duration;
import java.time.Instant;


/**
 * What the water heater does. All its rules are in {@link #next}, so you can read them in one place
 * and test them without the rest of the house.
 */
public sealed interface Heating {

	/**
	 * The shortest work of the heater. A small cloud takes the surplus away for a moment, and
	 * without this time the relay would click all day.
	 */
	Duration SHORTEST_WORK = Duration.ofMinutes(1);

	/**
	 * How much the water must cool down before the heater starts again, in degrees.
	 */
	double HYSTERESIS = 3;

	/**
	 * The heater is off and waits for cold water and free energy.
	 */
	record Off() implements Heating {}

	/**
	 * The heater warms the water.
	 *
	 * @param since when the heater started
	 */
	record On(Instant since) implements Heating {

		/**
		 * Checks whether the heater worked long enough to stop because of a cloud.
		 *
		 * @param now the current time
		 * @return True after {@link #SHORTEST_WORK}
		 */
		boolean mayStop(final Instant now) {
			final var end = since.plus(SHORTEST_WORK);
			return !now.isBefore(end);
		}
	}

	/**
	 * Computes the next state.
	 *
	 * @param hasEnergy whether the surplus is enough for the heater
	 * @param temperature the temperature of the water
	 * @param target the temperature that we want
	 * @param now the current time
	 * @return The next state, or this one when nothing changes
	 */
	default Heating next(
		final boolean hasEnergy,
		final double temperature,
		final double target,
		final Instant now) {

		final var isHot = temperature >= target;
		final var isCold = temperature <= target - HYSTERESIS;

		return switch (this) {
			case Off _ when hasEnergy && isCold -> new On(now);
			case On _ when isHot -> new Off();
			case On on when !hasEnergy && on.mayStop(now) -> new Off();
			case Off off -> off;
			case On on -> on;
		};
	}
}
