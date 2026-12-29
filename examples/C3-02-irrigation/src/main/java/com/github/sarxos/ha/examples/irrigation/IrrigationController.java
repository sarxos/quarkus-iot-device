package com.github.sarxos.ha.examples.irrigation;

import static com.github.sarxos.ha.examples.irrigation.IrrigationMeta.Entities.LAWN;
import static com.github.sarxos.ha.examples.irrigation.IrrigationMeta.Entities.VEGETABLES;

import java.time.Duration;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.Entity;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Tick;

import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Moves the valves when the switches change, and ends the watering after the set time. It never
 * checks whether both valves are open. That rule is in {@link Irrigation}, and a command that
 * breaks it does not get here.
 */
@Singleton
public class IrrigationController {

	@Inject
	Irrigation device;

	@Inject
	Valves valves;

	/**
	 * Moves the valve of the lawn.
	 *
	 * @param change the change of the switch
	 */
	void onLawn(@Observes @Entity(LAWN) final Changed<Boolean> change) {
		move(Zone.LAWN, change);
	}

	/**
	 * Moves the valve of the vegetables.
	 *
	 * @param change the change of the switch
	 */
	void onVegetables(@Observes @Entity(VEGETABLES) final Changed<Boolean> change) {
		move(Zone.VEGETABLES, change);
	}

	/**
	 * Ends the watering of a zone that got enough water.
	 *
	 * @param tick the tick, only its arrival matters
	 */
	void onTick(@Observes final Tick tick) {

		if (isWateredEnough(device.lawn)) {
			device.stopLawn();
		}

		if (isWateredEnough(device.vegetables)) {
			device.stopVegetables();
		}
	}

	private void move(final Zone zone, final Changed<Boolean> change) {

		final var isOpen = change.newValue();

		if (isOpen) {
			valves.open(zone);
		} else {
			valves.close(zone);
		}
	}

	/**
	 * Checks whether a valve is open for the whole watering time.
	 *
	 * @param valve the switch of the valve
	 * @return True when it is time to close the valve
	 */
	private boolean isWateredEnough(final State<Boolean> valve) {

		final var isOpen = valve.get();

		if (!isOpen) {
			return false;
		}

		final var minutes = device.wateringTime.get();
		final var limit = Duration.ofMinutes(minutes);
		final var openFor = valve.age();

		return openFor.compareTo(limit) >= 0;
	}
}
