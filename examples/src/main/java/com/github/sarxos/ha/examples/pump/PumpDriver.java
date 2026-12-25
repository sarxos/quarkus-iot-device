package com.github.sarxos.ha.examples.pump;

import static com.github.sarxos.ha.examples.pump.TankPumpMeta.Entities.PUMP;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.Entity;

import io.quarkus.logging.Log;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Starts and stops the motor when the {@code pump} entity changes. It is an effect, not logic:
 * the reducer decides whether the pump runs, and the motor only follows. A refused command never
 * reaches this observer, because the framework fires no change for it.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
public class PumpDriver {

	@Inject
	PumpMotor motor;

	/**
	 * Follows the pump entity with the motor.
	 *
	 * @param change the change of the pump entity
	 */
	void onPump(@Observes @Entity(PUMP) final Changed<Boolean> change) {

		Log.infof("Pump %s -> %s, by %s", change.oldValue(), change.newValue(), change.source());

		final var running = Boolean.TRUE.equals(change.newValue());

		if (running) {
			motor.start();
		} else {
			motor.stop();
		}
	}
}
