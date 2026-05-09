package pl.beczkochron;

import pl.beczkochron.ha.HADevice;
import pl.beczkochron.ha.NumberEntity;
import pl.beczkochron.ha.SensorEntity;
import pl.beczkochron.ha.SwitchEntity;


/**
 * Barrel liquid level monitor and pump controller.
 *
 * @author Bartosz Firyn (sarxos)
 */
public class Beczkochron extends HADevice {

	private final LevelSensor sensor;

	final SensorEntity liquidLevel = new SensorEntity("liquid_level", "Poziom cieczy", "cm");
	final SwitchEntity pump = new SwitchEntity("pump", "Pompa");
	final NumberEntity maxPumpTime = new NumberEntity("max_pump_time", "Max czas pompy", 1, 3600, "s");
	final NumberEntity upperLevel = new NumberEntity("upper_level", "Górny poziom", 0, 200, "cm");
	final NumberEntity lowerLevel = new NumberEntity("lower_level", "Dolny poziom", 0, 200, "cm");

	public Beczkochron(final String deviceId, final String name, final LevelSensor sensor) {

		super(deviceId, name, "DIY", "BeczkoChron v1");

		this.sensor = sensor;

		maxPumpTime.value(300);
		upperLevel.value(80);
		lowerLevel.value(20);

		register(liquidLevel);
		register(pump);
		register(maxPumpTime);
		register(upperLevel);
		register(lowerLevel);
	}

	@Override
	public void loop() {
		liquidLevel.value(sensor.read());
	}
}
