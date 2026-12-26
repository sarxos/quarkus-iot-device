package com.github.sarxos.ha.deployment.errors;

import static com.github.sarxos.ha.deployment.utils.MessageUtils.substitute;
import static org.apache.commons.lang3.StringUtils.isBlank;

import java.util.Map;

import org.jboss.jandex.AnnotationTarget;

import com.github.sarxos.ha.api.SensorDeviceClass;


/**
 * A sensor declares a unit that Home Assistant does not accept for its device class, for example
 * {@code deviceClass = VOLUME} with {@code unit = "cm"}. Home Assistant would refuse the sensor.
 *
 * @author Bartosz Firyn (sarxos)
 */
@SuppressWarnings("serial")
public final class IncompatibleUnitException extends ModelException {

	/**
	 * Creates the exception.
	 *
	 * @param sensor the sensor field or method
	 * @param deviceClass the declared device class
	 * @param unit the declared unit, empty when none
	 */
	public IncompatibleUnitException(
		final AnnotationTarget sensor,
		final SensorDeviceClass deviceClass,
		final String unit) {

		super(message(sensor, deviceClass, unit));
	}

	/**
	 * Makes the message.
	 *
	 * @param sensor the sensor field or method
	 * @param deviceClass the declared device class
	 * @param unit the declared unit, empty when none
	 * @return Message that names the sensor and the units Home Assistant accepts
	 */
	private static String message(
		final AnnotationTarget sensor,
		final SensorDeviceClass deviceClass,
		final String unit) {

		final var entity = describe(sensor);
		final var declaredUnit = describeUnit(unit);
		final var units = String.join(", ", deviceClass.units());
		final var values = Map.of(
			"entity", entity,
			"deviceClass", deviceClass,
			"declaredUnit", declaredUnit,
			"units", units);

		return substitute("""
			Sensor ${entity} has device class ${deviceClass}, which Home Assistant does not accept \
			${declaredUnit}. Set the unit to one of ${units}, or change the device class.""", values);
	}

	/**
	 * Describes the declared unit for the message, so that the sentence reads well with and
	 * without a unit.
	 *
	 * @param unit the declared unit, empty when none
	 * @return Either {@code without a unit} or {@code with unit 'cm'}
	 */
	private static String describeUnit(final String unit) {

		if (isBlank(unit)) {
			return "without a unit";
		}

		return "with unit '" + unit + "'";
	}
}
