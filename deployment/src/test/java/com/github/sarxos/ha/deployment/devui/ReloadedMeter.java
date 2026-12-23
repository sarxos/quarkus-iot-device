package com.github.sarxos.ha.deployment.devui;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sensor;


/**
 * Device of {@link SensorMethodReloadTest}. The test changes the body of the sampling method in
 * dev mode, so the class has its own source file.
 */
@HaDevice(
	id = "meter",
	name = "Meter")
public class ReloadedMeter {

	@Sensor(
		name = "Flow",
		every = "1s")
	double flow() {
		return 3.0;
	}

	@Sensor(name = "Doubled")
	double doubled() {
		return flow() * 2;
	}
}
