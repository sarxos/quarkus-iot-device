package com.github.sarxos.ha.examples.pump;

import jakarta.annotation.Priority;
import jakarta.enterprise.inject.Reserve;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Simulated tank. Water flows in slowly all the time, and the pump takes it out quickly while the
 * motor runs. Values change per read, that is per sampling period. It is a reserve bean, so a
 * real {@link LevelSensor} bean replaces it.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
@Reserve
@Priority(0)
public class LevelSensorSim implements LevelSensor {

	private static final double INFLOW = 0.5;
	private static final double OUTFLOW = 3.0;

	@Inject
	PumpMotor motor;

	/**
	 * The tank starts almost full, so the pump starts soon after the start.
	 */
	private double level = 75.0;

	@Override
	public double level() {

		final var outflow = motor.isRunning() ? OUTFLOW : 0;

		level = Math.clamp(level + INFLOW - outflow, 0, 200);

		return Math.round(level * 10.0) / 10.0;
	}
}
