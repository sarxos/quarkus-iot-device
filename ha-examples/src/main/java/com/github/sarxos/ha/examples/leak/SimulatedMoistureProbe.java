package com.github.sarxos.ha.examples.leak;

import jakarta.annotation.Priority;
import jakarta.enterprise.inject.Reserve;
import jakarta.inject.Singleton;


/**
 * Probe that is always dry. It is a reserve bean, so a real {@link MoistureProbe} bean replaces it.
 * To see the guard react without hardware, enable {@code ha.overrides.enabled} and send
 * {@code ON} to the {@code home/leak_guard/leak/set} topic, which holds the sensor wet until an
 * empty command releases it.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
@Reserve
@Priority(0)
public class SimulatedMoistureProbe implements MoistureProbe {

	private static final boolean DRY = false;

	@Override
	public boolean isWet() {
		return DRY;
	}
}
