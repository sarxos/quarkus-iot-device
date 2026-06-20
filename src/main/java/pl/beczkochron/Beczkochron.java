package pl.beczkochron;

import java.time.Duration;
import java.time.Instant;

import pl.beczkochron.ha.Entity;
import pl.beczkochron.ha.HADevice;
import pl.beczkochron.ha.NumberEntity;
import pl.beczkochron.ha.SensorEntity;
import pl.beczkochron.ha.SwitchEntity;

import io.quarkus.logging.Log;


/**
 * Barrel liquid level monitor and pump controller.
 *
 * @author Bartosz Firyn (sarxos)
 */
public class Beczkochron extends HADevice {

	private final LevelSensor sensor;

	/**
	 * When the pump was turned on, null when it is off.
	 */
	private Instant pumpStart;

	final SensorEntity liquidLevel = new SensorEntity("liquid_level", "Poziom cieczy", "cm");
	final SwitchEntity pump = new SwitchEntity("pump", "Pompa");
	final NumberEntity maxPumpTime = new NumberEntity("max_pump_time", "Max czas pompy", 1, 3600, "s");
	final NumberEntity upperLevel = new NumberEntity("upper_level", "Górny poziom", 0, 200, "cm");
	final NumberEntity lowerLevel = new NumberEntity("lower_level", "Dolny poziom", 0, 200, "cm");

	public Beczkochron(final BeczkochronConfig config, final LevelSensor sensor) {

		super(config.device().id(), config.device().name(), "DIY", "BeczkoChron v1");

		this.sensor = sensor;

		maxPumpTime.value(config.maxPumpTime());
		upperLevel.value(config.upperLevel());
		lowerLevel.value(config.lowerLevel());

		register(liquidLevel);
		register(pump);
		register(maxPumpTime);
		register(upperLevel);
		register(lowerLevel);
	}

	@Override
	public void loop() {

		final var level = sensor.read();

		liquidLevel.value(level);

		final var upper = upperLevel.value();
		final var lower = lowerLevel.value();
		final var now = Instant.now();

		// safety - pump must not run forever, for example when the hose is blocked

		if (pump.isOn() && pumpStart != null) {
			final var elapsed = Duration.between(pumpStart, now);
			if (elapsed.toSeconds() >= maxPumpTime.value()) {
				Log.warnf("Pump timeout after %d s, pump OFF", elapsed.toSeconds());
				pump.on(false);
				pumpStart = null;
				return;
			}
		}

		if (!pump.isOn() && level > upper) {
			Log.infof("Level %.1f > upper %.0f, pump ON", level, upper);
			pump.on(true);
			pumpStart = now;
		} else if (pump.isOn() && level < lower) {
			Log.infof("Level %.1f < lower %.0f, pump OFF", level, lower);
			pump.on(false);
			pumpStart = null;
		}
	}

	public boolean isPumping() {
		return pump.isOn();
	}

	@Override
	protected void onCommand(final Entity entity, final String value) {
		if (entity == pump) {
			pumpStart = pump.isOn() ? Instant.now() : null;
		}
	}
}
