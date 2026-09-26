package pl.beczkochron;

import com.github.sarxos.ha.api.Tick;

import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Reads the level sensor on every tick.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
public class LevelSampler {

	@Inject
	Beczkochron device;

	@Inject
	LevelSensor sensor;

	void sample(@Observes final Tick tick) {

		final var level = sensor.read();

		device.liquidLevel.set(level);
	}
}
