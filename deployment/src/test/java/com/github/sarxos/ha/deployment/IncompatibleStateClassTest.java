package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.api.SensorDeviceClass.WIND_DIRECTION;
import static com.github.sarxos.ha.api.StateClass.MEASUREMENT;
import static com.github.sarxos.ha.api.StateClass.MEASUREMENT_ANGLE;
import static com.github.sarxos.ha.deployment.ModelErrors.expectAll;
import static com.github.sarxos.ha.deployment.ModelErrors.expectNone;
import static org.assertj.core.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.deployment.errors.IncompatibleStateClassException;

import io.quarkus.test.QuarkusExtensionTest;


/**
 * An angle with the state class of other values fails the build, because its statistics would be
 * wrong. The state class of an angle with another unit than degrees fails the build too, because
 * Home Assistant would refuse the sensor.
 */
class IncompatibleStateClassTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(WeatherStation.class))
		.assertException(expectAll(
			IncompatibleStateClassException.class,
			"WeatherStation#wind has device class WIND_DIRECTION, which is an angle, so state class MEASUREMENT",
			"WeatherStation#panel has state class MEASUREMENT_ANGLE, which Home Assistant accepts only with unit '°'")
			.andThen(expectNone(
				IncompatibleStateClassException.class,
				"WeatherStation#gust"))
			.andThen(expectNone(
				IncompatibleStateClassException.class,
				"WeatherStation#breeze")));

	@Test
	void test_failsBuild() {
		fail("The build must fail, so this method is never called.");
	}

	/**
	 * Device with two wrong angles and two correct ones.
	 */
	@HaDevice(name = "Weather station")
	static class WeatherStation {

		/**
		 * Direction of the wind, wrongly with an arithmetic mean.
		 */
		@Sensor(
			name = "Wind",
			unit = "°",
			deviceClass = WIND_DIRECTION,
			stateClass = MEASUREMENT)
		State<Double> wind;

		/**
		 * Angle of the solar panel, wrongly in radians.
		 */
		@Sensor(
			name = "Panel",
			unit = "rad",
			stateClass = MEASUREMENT_ANGLE)
		State<Double> panel;

		/**
		 * Direction of the last gust, a correct sensor with statistics.
		 */
		@Sensor(
			name = "Gust",
			unit = "°",
			deviceClass = WIND_DIRECTION,
			stateClass = MEASUREMENT_ANGLE)
		State<Double> gust;

		/**
		 * Direction of the breeze, a correct sensor without statistics.
		 */
		@Sensor(
			name = "Breeze",
			unit = "°",
			deviceClass = WIND_DIRECTION)
		State<Double> breeze;
	}
}
