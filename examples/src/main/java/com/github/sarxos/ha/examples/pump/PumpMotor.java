package com.github.sarxos.ha.examples.pump;

/**
 * Hardware that moves the water, for example the motor of the pump on a relay.
 *
 * @author Bartosz Firyn (sarxos)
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
	 * Tells whether the motor runs.
	 *
	 * @return True when the pump takes water out
	 */
	boolean isRunning();
}
