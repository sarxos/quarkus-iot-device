package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.api.SensorDeviceClass.DATE;
import static com.github.sarxos.ha.api.SensorDeviceClass.ENUM;
import static com.github.sarxos.ha.api.SensorDeviceClass.PH;
import static com.github.sarxos.ha.api.SensorDeviceClass.TEMPERATURE;
import static com.github.sarxos.ha.api.SensorDeviceClass.TIMESTAMP;
import static com.github.sarxos.ha.api.StateClass.MEASUREMENT;
import static com.github.sarxos.ha.deployment.ModelErrors.expectAll;
import static com.github.sarxos.ha.deployment.ModelErrors.expectNone;
import static com.github.sarxos.ha.runtime.ModelConfig.NON_STANDARD_UNITS;
import static org.assertj.core.api.Assertions.fail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.deployment.errors.IncompatibleDeviceClassException;
import com.github.sarxos.ha.deployment.errors.IncompatibleUnitException;

import io.quarkus.test.QuarkusExtensionTest;


/**
 * A value type, a state class or a unit that the device class does not allow fails the build,
 * because Home Assistant would refuse the values. A unit from the configuration does not help a
 * text, which never has a unit.
 */
class IncompatibleDeviceClassTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Pool.class))
		.overrideConfigKey(NON_STANDARD_UNITS, "furlong")
		.assertException(expectAll(
			IncompatibleDeviceClassException.class,
			"Pool#cleaned has device class TIMESTAMP, which needs a text, but its values are of type Double",
			"Pool#temperature has device class TEMPERATURE, which needs a number, but its values are of type String",
			"Pool#opened has device class DATE, which is a text, so it cannot have state class MEASUREMENT")
			.andThen(expectNone(
				IncompatibleDeviceClassException.class,
				"Pool#season"))
			.andThen(expectAll(
				IncompatibleUnitException.class,
				"Pool#acidity has device class PH, which Home Assistant does not accept with unit 'pH'. Remove the unit",
				"Pool#mode has device class ENUM, which Home Assistant does not accept with unit 'furlong'. Remove the unit")));

	@Test
	void test_failsBuild() {
		fail("The build must fail, so this method is never called.");
	}

	/**
	 * Device with one mistake in every sensor except the last one.
	 */
	@HaDevice(name = "Pool")
	static class Pool {

		/**
		 * Moment of the last cleaning, wrongly a number.
		 */
		@Sensor(
			name = "Cleaned",
			deviceClass = TIMESTAMP)
		State<Double> cleaned;

		/**
		 * Temperature of the water, wrongly a text.
		 */
		@Sensor(
			name = "Temperature",
			unit = "°C",
			deviceClass = TEMPERATURE)
		State<String> temperature;

		/**
		 * Day of the opening, wrongly with a state class.
		 */
		@Sensor(
			name = "Opened",
			deviceClass = DATE,
			stateClass = MEASUREMENT)
		State<String> opened;

		/**
		 * Acidity of the water, wrongly with a unit.
		 */
		@Sensor(
			name = "Acidity",
			unit = "pH",
			deviceClass = PH)
		State<Double> acidity;

		/**
		 * Mode of the pump, wrongly with a unit, which is also in the configuration.
		 */
		@Sensor(
			name = "Mode",
			unit = "furlong",
			deviceClass = ENUM)
		State<String> mode;

		/**
		 * Season, a correct sensor.
		 */
		@Sensor(
			name = "Season",
			deviceClass = ENUM)
		State<String> season;
	}
}
