package com.github.sarxos.ha.examples.solarhome.panels;

import static java.lang.Math.max;
import static java.lang.Math.round;
import static java.lang.Math.sin;

import com.github.sarxos.ha.api.TimeService;
import com.github.sarxos.ha.examples.solarhome.energy.SimulatedDay;

import jakarta.annotation.Priority;
import jakarta.enterprise.inject.Reserve;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Panels under a sky without clouds. The power grows from the sunrise to the noon and drops to zero
 * at the sunset. CDI uses this bean when the application has no other {@link Inverter}.
 */
@Singleton
@Reserve
@Priority(0)
public class InverterSim implements Inverter {

	/**
	 * Power at noon, in watts.
	 */
	private static final double PEAK = 4000;

	@Inject
	TimeService time;

	@Override
	public double power() {

		// The position in the day, from 0 to 1, gives the angle of a sine wave. Its upper half is
		// the day and its lower half, with no sun, is the night.

		final var position = SimulatedDay.positionOf(time.now());
		final var sun = max(0, sin(2 * Math.PI * position));

		return round(PEAK * sun);
	}
}
