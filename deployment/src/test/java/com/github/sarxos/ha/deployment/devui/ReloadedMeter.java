package com.github.sarxos.ha.deployment.devui;

import com.github.sarxos.ha.api.Computing;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;


/**
 * Device of {@link SensorMethodReloadTest}. The test changes the body of the sampling method in
 * dev mode, so the class has its own source file.
 */
@HaDevice(
	id = "meter",
	name = "Meter")
public class ReloadedMeter {

	@Sampling(every = "1s")
	@Sensor(name = "Flow")
	double flow() {
		return 3.0;
	}

	@Computing
	@Sensor(name = "Doubled")
	double doubled() {
		return flow() * 2;
	}
}
