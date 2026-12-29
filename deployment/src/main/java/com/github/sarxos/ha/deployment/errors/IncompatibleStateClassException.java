package com.github.sarxos.ha.deployment.errors;

import static com.github.sarxos.ha.deployment.utils.MessageUtils.substitute;

import java.util.Map;

import org.jboss.jandex.AnnotationTarget;

import com.github.sarxos.ha.api.SensorDeviceClass;
import com.github.sarxos.ha.api.StateClass;


/**
 * A sensor of an angle has a state class that gives wrong statistics, or a sensor with the state
 * class of an angle has another unit than degrees. For example, the arithmetic mean of the wind
 * directions 359 and 1 is 180, which is the opposite direction.
 */
@SuppressWarnings("serial")
public final class IncompatibleStateClassException extends ModelException {

	/**
	 * Creates the exception.
	 *
	 * @param message full sentences saying what is wrong, where, and what to change
	 */
	private IncompatibleStateClassException(final String message) {
		super(message);
	}

	/**
	 * Creates the exception for a sensor of an angle with a state class for other values.
	 *
	 * @param sensor the sensor field or method
	 * @param sensorDeviceClass the declared device class
	 * @param sensorStateClass the declared state class
	 * @return New exception
	 */
	public static IncompatibleStateClassException angleExpected(
		final AnnotationTarget sensor,
		final SensorDeviceClass sensorDeviceClass,
		final StateClass sensorStateClass) {

		final var entity = describe(sensor);
		final var values = Map.of(
			"entity", entity,
			"deviceClass", sensorDeviceClass,
			"stateClass", sensorStateClass,
			"expected", StateClass.MEASUREMENT_ANGLE);

		return new IncompatibleStateClassException(substitute("""
			Sensor ${entity} has device class ${deviceClass}, which is an angle, so state class \
			${stateClass} gives wrong statistics. Change the state class to ${expected}, or remove it.""", values));
	}

	/**
	 * Creates the exception for a sensor with the state class of an angle and a wrong unit. Home
	 * Assistant would refuse the sensor.
	 *
	 * @param sensor the sensor field or method
	 * @param sensorStateClass the declared state class
	 * @param unit the only unit that Home Assistant accepts for it
	 * @return New exception
	 */
	public static IncompatibleStateClassException unitExpected(
		final AnnotationTarget sensor,
		final StateClass sensorStateClass,
		final String unit) {

		final var entity = describe(sensor);
		final var values = Map.of(
			"entity", entity,
			"stateClass", sensorStateClass,
			"unit", unit);

		return new IncompatibleStateClassException(substitute("""
			Sensor ${entity} has state class ${stateClass}, which Home Assistant accepts only with unit \
			'${unit}'. Set the unit to ${unit}, or change the state class.""", values));
	}
}
