package com.github.sarxos.ha.examples.tankpump;

/**
 * Hardware that moves the water, for example the motor of the pump on a relay.
 *
 * @see PumpMotorSim
 */
public interface PumpMotor {

	/**
	 * Starts the motor, so the pump takes water out of the tank.
	 */
	void start();

	/**
	 * Stops the motor.
	 */
	void stop();

	/**
	 * Indicates whether the motor runs.
	 *
	 * @return True when the pump takes water out
	 */
	boolean isRunning();
}
