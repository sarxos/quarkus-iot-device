package com.github.sarxos.ha.examples.washingmachine;

import java.time.Duration;

import com.github.sarxos.ha.api.TimeService;

import jakarta.annotation.Priority;
import jakarta.enterprise.inject.Reserve;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Meter of a machine that washes again and again. One wash with the break after it takes 15
 * minutes, so you do not have to wait two hours to see the result. CDI uses this bean when the
 * application has no other {@link PowerMeter}.
 */
@Singleton
@Reserve
@Priority(0)
public class PowerMeterSim implements PowerMeter {

	/**
	 * A part of the wash, in the order in which the machine does them.
	 */
	private enum Phase {

		/**
		 * The program is chosen, the door is closed.
		 */
		STANDBY(1, 1.5),

		/**
		 * The heater warms the water.
		 */
		HEATING(2, 2100),

		/**
		 * The laundry soaks, and the drum does not move.
		 */
		SOAKING(1, 3),

		/**
		 * The drum turns.
		 */
		WASHING(2, 220),

		/**
		 * The drum spins fast.
		 */
		SPINNING(1, 480),

		/**
		 * The program is over, only the light on the panel is lit.
		 */
		FINISHED(8, 1.5);

		private final Duration duration;
		private final double power;

		Phase(final int minutes, final double power) {
			this.duration = Duration.ofMinutes(minutes);
			this.power = power;
		}
	}

	private static final long CYCLE_SECONDS = Duration
		.ofMinutes(15)
		.toSeconds();

	@Inject
	TimeService time;

	@Override
	public double power() {

		var secondsLeft = time
			.now()
			.getEpochSecond() % CYCLE_SECONDS;

		// Walk through the phases until the one that contains the current moment of the cycle.

		for (final var phase : Phase.values()) {

			final var length = phase.duration.toSeconds();

			if (secondsLeft < length) {
				return phase.power;
			}

			secondsLeft -= length;
		}

		throw new IllegalStateException("The phases do not fill the whole cycle");
	}
}
