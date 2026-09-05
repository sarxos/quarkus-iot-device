package pl.beczkochron;

import io.quarkus.scheduler.Scheduled;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Reads the level sensor periodically.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
public class LevelSampler {

	@Inject
	Beczkochron device;

	@Inject
	LevelSensor sensor;

	@Scheduled(every = "5s")
	void sample() {

		final var level = sensor.read();

		device.liquidLevel.set(level);
	}
}
