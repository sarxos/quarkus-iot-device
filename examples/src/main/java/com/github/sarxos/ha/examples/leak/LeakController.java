package com.github.sarxos.ha.examples.leak;

import static com.github.sarxos.ha.examples.leak.LeakGuardMeta.Entities.LEAK;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.Entity;
import com.github.sarxos.ha.api.Tick;

import io.quarkus.logging.Log;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Reads the moisture probe on every tick and closes the water supply when a leak appears.
 * <p>
 * The reaction does not wait for the next tick. Setting {@code leak} fires a {@link Changed} event
 * synchronously, and {@link #onLeak(Changed)} closes the valve before the call that set the leak
 * returns. Home Assistant then receives both changes - the leak and the closed water supply.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
public class LeakController {

	@Inject
	LeakGuard device;

	@Inject
	MoistureProbe probe;

	void sample(@Observes final Tick tick) {

		final var wet = probe.isWet();

		device.leak.set(wet);
	}

	/**
	 * Closes the water supply when the leak appears. Nothing happens when the leak disappears. Only
	 * a person opens the water supply again, after a check of the damage.
	 *
	 * @param change the change of the {@code leak} entity
	 */
	void onLeak(@Observes @Entity(LEAK) final Changed<Boolean> change) {

		final var leaking = change.newValue();

		if (!leaking) {
			Log.info("Leak is gone, the water supply may be opened again");
			return;
		}

		Log.warn("Leak detected, closing the water supply");

		device.closeWaterSupply();
	}
}
