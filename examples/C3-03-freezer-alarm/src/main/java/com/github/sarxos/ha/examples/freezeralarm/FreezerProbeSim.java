package com.github.sarxos.ha.examples.freezeralarm;

import jakarta.annotation.Priority;
import jakarta.enterprise.inject.Reserve;
import jakarta.inject.Singleton;


/**
 * Probe in a freezer that is always cold enough. A test can pull out its cable. CDI uses this bean
 * when the application has no other {@link FreezerProbe}.
 */
@Singleton
@Reserve
@Priority(0)
public class FreezerProbeSim implements FreezerProbe {

	private static final double COLD = -18.0;

	private volatile boolean connected = true;

	@Override
	public double temperature() {

		if (!connected) {
			throw new IllegalStateException("The freezer probe is not connected");
		}

		return COLD;
	}

	@Override
	public boolean isConnected() {
		return connected;
	}

	/**
	 * Pulls the cable out or puts it back.
	 *
	 * @param connected whether the cable is in
	 */
	void setConnected(final boolean connected) {
		this.connected = connected;
	}
}
