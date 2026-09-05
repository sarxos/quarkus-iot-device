package pl.beczkochron;

import java.time.Duration;
import java.time.Instant;

import com.github.sarxos.ha.api.TimeService;

import io.quarkus.logging.Log;
import io.quarkus.scheduler.Scheduled;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Turns the pump on above the upper level and off below the lower level. Stops it when it runs
 * longer than the max pump time.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
public class PumpController {

	@Inject
	Beczkochron device;

	@Inject
	TimeService time;

	/**
	 * When the controller started the pump, null when it is off.
	 */
	private Instant pumpStart;

	@Scheduled(every = "1s")
	void step() {

		final var level = device.liquidLevel.get();

		if (level == null) {
			return;
		}

		final var on = Boolean.TRUE.equals(device.pump.get());
		final var upper = device.upperLevel.get();
		final var lower = device.lowerLevel.get();
		final var maxRuntime = Duration.ofSeconds(device.maxPumpTime.get());
		final var now = time.now();

		if (on && pumpStart != null && Duration.between(pumpStart, now).compareTo(maxRuntime) >= 0) {
			Log.warnf("Pump runs longer than %s, pump OFF", maxRuntime);
			device.pump.set(false);
			pumpStart = null;
			return;
		}

		if (!on && level > upper) {
			Log.infof("Level %.1f > upper %.0f, pump ON", level, upper);
			device.pump.set(true);
			pumpStart = now;
		} else if (on && level < lower) {
			Log.infof("Level %.1f < lower %.0f, pump OFF", level, lower);
			device.pump.set(false);
			pumpStart = null;
		}
	}
}
