package com.github.sarxos.ha.deployment.devui;

import com.github.sarxos.ha.api.Computing;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.Source;
import com.github.sarxos.ha.api.State;

import jakarta.inject.Singleton;


/**
 * Device of {@link SensorReloadTest}. The test changes the body of the sampling method and adds a
 * field in dev mode, so the class has its own source file.
 */
@HaDevice(
	id = "meter",
	name = "Meter")
public class ReloadedMeter {

	/**
	 * Source of the values of the fields.
	 */
	@Singleton
	public static class Pipe {

		/**
		 * Returns the pressure in the pipe.
		 *
		 * @return Pressure, always the same
		 */
		public double pressure() {
			return 2.0;
		}

		/**
		 * Returns the temperature of the pipe. No field reads it until the test adds one.
		 *
		 * @return Temperature, always the same
		 */
		public double temperature() {
			return 20.0;
		}
	}

	// Fields with a source.

	@Sampling(every = "1s")
	@Sensor(name = "Pressure")
	State<Double> pressure = Source.of(Pipe::pressure);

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
