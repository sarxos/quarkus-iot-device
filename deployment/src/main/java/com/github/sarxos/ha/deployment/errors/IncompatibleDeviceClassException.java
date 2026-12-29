package com.github.sarxos.ha.deployment.errors;

import static com.github.sarxos.ha.deployment.utils.MessageUtils.substitute;

import java.util.Map;

import org.jboss.jandex.AnnotationTarget;
import org.jboss.jandex.Type;

import com.github.sarxos.ha.api.SensorDeviceClass;
import com.github.sarxos.ha.api.StateClass;


/**
 * A sensor has a value type or a state class that its device class does not allow. For example, a
 * timestamp is a text, so {@code deviceClass = TIMESTAMP} is not allowed on a {@code State<Double>}.
 * Home Assistant would refuse the values of such a sensor.
 */
@SuppressWarnings("serial")
public final class IncompatibleDeviceClassException extends ModelException {

	/**
	 * Creates the exception.
	 *
	 * @param message full sentences saying what is wrong, where, and what to change
	 */
	private IncompatibleDeviceClassException(final String message) {
		super(message);
	}

	/**
	 * Creates the exception for a sensor with numbers and a device class that needs a text.
	 *
	 * @param sensor the sensor field or method
	 * @param sensorDeviceClass the declared device class
	 * @param valueType the value type of the sensor
	 * @return New exception
	 */
	public static IncompatibleDeviceClassException textExpected(
		final AnnotationTarget sensor,
		final SensorDeviceClass sensorDeviceClass,
		final Type valueType) {

		final var values = values(sensor, sensorDeviceClass, describe(valueType));

		return new IncompatibleDeviceClassException(substitute("""
			Sensor ${entity} has device class ${deviceClass}, which needs a text, but its values are of \
			type ${actual}. Change the value type to String, or change the device class.""", values));
	}

	/**
	 * Creates the exception for a sensor with texts and a device class that needs a number.
	 *
	 * @param sensor the sensor field or method
	 * @param sensorDeviceClass the declared device class
	 * @param valueType the value type of the sensor
	 * @return New exception
	 */
	public static IncompatibleDeviceClassException numberExpected(
		final AnnotationTarget sensor,
		final SensorDeviceClass sensorDeviceClass,
		final Type valueType) {

		final var values = values(sensor, sensorDeviceClass, describe(valueType));

		return new IncompatibleDeviceClassException(substitute("""
			Sensor ${entity} has device class ${deviceClass}, which needs a number, but its values are \
			of type ${actual}. Change the value type to Double, Integer or Long, or change the device \
			class.""", values));
	}

	/**
	 * Creates the exception for a sensor with a state class and a device class that needs a text.
	 * Home Assistant makes statistics from the state class, and a text has none.
	 *
	 * @param sensor the sensor field or method
	 * @param sensorDeviceClass the declared device class
	 * @param sensorStateClass the declared state class
	 * @return New exception
	 */
	public static IncompatibleDeviceClassException stateClass(
		final AnnotationTarget sensor,
		final SensorDeviceClass sensorDeviceClass,
		final StateClass sensorStateClass) {

		final var values = values(sensor, sensorDeviceClass, sensorStateClass.name());

		return new IncompatibleDeviceClassException(substitute("""
			Sensor ${entity} has device class ${deviceClass}, which is a text, so it cannot have state \
			class ${actual}. Remove the state class, or change the device class.""", values));
	}

	/**
	 * Collects the values that all messages have.
	 *
	 * @param sensor the sensor field or method
	 * @param sensorDeviceClass the declared device class
	 * @param actual the declared value type or state class
	 * @return Values by placeholder name
	 */
	private static Map<String, Object> values(
		final AnnotationTarget sensor,
		final SensorDeviceClass sensorDeviceClass,
		final String actual) {

		final var entity = describe(sensor);

		return Map.of(
			"entity", entity,
			"deviceClass", sensorDeviceClass,
			"actual", actual);
	}
}
