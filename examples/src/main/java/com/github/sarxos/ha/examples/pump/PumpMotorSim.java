package com.github.sarxos.ha.examples.pump;

import io.quarkus.logging.Log;
import jakarta.annotation.Priority;
import jakarta.enterprise.inject.Reserve;
import jakarta.inject.Singleton;


/**
 * Motor that only remembers and logs whether it runs. It is a reserve bean, so a real
 * {@link PumpMotor} bean replaces it.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
@Reserve
@Priority(0)
public class PumpMotorSim implements PumpMotor {

	private volatile boolean running;

	@Override
	public void start() {
		running = true;
		Log.info("Motor started, the pump empties the tank");
	}

	@Override
	public void stop() {
		running = false;
		Log.info("Motor stopped");
	}

	@Override
	public boolean isRunning() {
		return running;
	}
}
