package com.github.sarxos.ha.examples.lamp;

import static com.github.sarxos.ha.examples.lamp.GardenLampMeta.Entities.LAMP;

import java.time.Duration;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.Entity;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Tick;

import io.quarkus.logging.Log;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Moves the relay when the lamp entity changes, and switches the lamp off after the configured
 * time.
 * <p>
 * The relay follows the entity, never the other way round. Every effective change of an entity
 * fires a {@link Changed} event, whoever caused it - Home Assistant, the web UI, the value restored
 * from the broker at start, or this class itself. Observing the change is therefore the single
 * place where the hardware is moved, and the relay can never disagree with what Home Assistant
 * shows.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
public class LampController {

	@Inject
	GardenLamp device;

	@Inject
	Relay relay;

	/**
	 * Receives every change of the {@code lamp} entity. The {@link Entity} qualifier selects the
	 * entity by its identifier. An observer without it receives changes of all entities.
	 *
	 * @param change the change, with the old and the new value
	 */
	void onLamp(@Observes @Entity(LAMP) final Changed<Boolean> change) {

		Log.infof("Lamp %s -> %s, requested by %s", change.oldValue(), change.newValue(), change.source());

		final var lit = change.newValue();

		if (lit) {
			relay.close();
		} else {
			relay.open();
		}
	}

	/**
	 * Switches a lamp that is lit for too long off. {@link State#age()}
	 * tells how long ago the value last changed, so no timer of our own is needed.
	 *
	 * @param tick the tick, only its arrival matters
	 */
	void onTick(@Observes final Tick tick) {
		if (isLitTooLong()) {
			device.turnOff();
		}
	}

	private boolean isLitTooLong() {

		final var lit = device.lamp.get();

		if (!lit) {
			return false;
		}

		final var minutes = device.autoOff.get();

		if (minutes == 0) {
			return false;
		}

		final var limit = Duration.ofMinutes(minutes);
		final var litFor = device.lamp.age();

		return litFor.compareTo(limit) >= 0;
	}
}
