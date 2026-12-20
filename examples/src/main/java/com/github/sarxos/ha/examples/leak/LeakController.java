package com.github.sarxos.ha.examples.leak;

import static com.github.sarxos.ha.examples.leak.LeakGuardMeta.Entities.LEAK;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.Entity;

import io.quarkus.logging.Log;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Closes the water supply when a leak appears.
 * <p>
 * The reaction does not wait for the next tick. A new sample of {@code leak} fires a
 * {@link Changed} event synchronously, and {@link #onLeak(Changed)} closes the valve before the
 * sampling of that tick ends. Home Assistant then receives both changes - the leak and the closed
 * water supply.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
public class LeakController {

	@Inject
	LeakGuard device;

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
