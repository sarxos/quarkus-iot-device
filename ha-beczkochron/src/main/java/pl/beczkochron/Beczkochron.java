package pl.beczkochron;

import static com.github.sarxos.ha.api.SensorDeviceClass.DISTANCE;
import static com.github.sarxos.ha.api.StateClass.MEASUREMENT;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;

import io.quarkus.runtime.Startup;
import jakarta.inject.Singleton;


/**
 * Barrel liquid level monitor and pump controller.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Startup
@Singleton
@HaDevice(
	id = "beczkochron_01",
	name = "Beczkochron",
	manufacturer = "DIY",
	model = "BeczkoChron v1")
public class Beczkochron {

	@Sensor(
		name = "Poziom cieczy",
		unit = "cm",
		deviceClass = DISTANCE,
		stateClass = MEASUREMENT)
	State<Double> liquidLevel;

	@Switch(name = "Pompa")
	State<Boolean> pump;

	@Numeric(
		name = "Max czas pompy",
		unit = "s",
		min = 1,
		max = 3600,
		initial = 300)
	State<Integer> maxPumpTime;

	@Numeric(
		name = "Górny poziom",
		unit = "cm",
		min = 0,
		max = 200,
		initial = 80)
	State<Double> upperLevel;

	@Numeric(
		name = "Dolny poziom",
		unit = "cm",
		min = 0,
		max = 200,
		initial = 20)
	State<Double> lowerLevel;
}
