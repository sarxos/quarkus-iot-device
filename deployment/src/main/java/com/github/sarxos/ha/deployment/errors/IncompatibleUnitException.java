package com.github.sarxos.ha.deployment.errors;

import static org.apache.commons.lang3.StringUtils.isBlank;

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

		super("""
			Sensor %s has device class %s, which Home Assistant does not accept %s. \
			Set the unit to one of %s, or change the device class.""".formatted(
			describe(sensor),
			deviceClass,
			describeUnit(unit),
			String.join(", ", deviceClass.units())));
	}

	private static String describeUnit(final String unit) {

		if (isBlank(unit)) {
			return "without a unit";
		}

		return "with unit '" + unit + "'";
	}
}
