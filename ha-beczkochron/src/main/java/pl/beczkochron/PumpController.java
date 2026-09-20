package pl.beczkochron;

import java.time.Duration;
import java.util.Set;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.Entity;
import com.github.sarxos.ha.api.TimeService;

import io.quarkus.logging.Log;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Connects {@link PumpLogic} to the device: inputs come from entities and a timer, the result goes
 * to the {@code pump} and {@code pump_tripped} entities.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
public class PumpController {

	/**
	 * Entities written by this controller. Their changes are not inputs.
	 */
	private static final Set<String> OUTPUTS = Set.of("pump", "pump_tripped");

	@Inject
	Beczkochron device;

	@Inject
	TimeService time;

	private Pump pump = new Pump.Off();

	void onPumpCommand(@Observes @Entity("pump") final Changed<Boolean> change) {
		if (change.external()) {
			apply(PumpLogic.command(pump, change.newValue(), inputs()));
		}
	}

	void onInput(@Observes final Changed<?> change) {
		if (!OUTPUTS.contains(change.entity())) {
			step();
		}
	}

	@Scheduled(every = "1s")
	void onTimer() {
		step();
	}

	private void step() {
		if (hasLevel()) {
			apply(PumpLogic.next(pump, inputs()));
		}
	}

	private void apply(final Pump next) {

		if (!next.equals(pump)) {
			Log.infof("Pump %s -> %s", pump, next);
		}

		pump = next;

		device.pump.set(next instanceof Pump.On);
		device.pumpTripped.set(next instanceof Pump.Tripped);
	}

	/**
	 * Automatic steps wait for the first level measurement.
	 */
	private boolean hasLevel() {
		return device.liquidLevel.get() != null;
	}

	/**
	 * Collects the inputs. Before the first measurement the level counts as 0, which only matters
	 * for manual commands.
	 */
	private PumpInputs inputs() {

		final var measured = device.liquidLevel.get();
		final var level = measured == null ? 0.0 : measured;
		final var upper = device.upperLevel.get();
		final var lower = device.lowerLevel.get();
		final var maxRuntime = Duration.ofSeconds(device.maxPumpTime.get());
		final var now = time.now();

		return new PumpInputs(level, upper, lower, maxRuntime, now);
	}
}
