package com.github.sarxos.ha.deployment.errors;

import static com.github.sarxos.ha.deployment.utils.MessageUtils.substitute;
import static com.github.sarxos.ha.runtime.ModelConfig.NON_STANDARD_UNITS;
import static java.util.stream.Collectors.joining;
import static org.apache.commons.lang3.StringUtils.isBlank;

import java.util.Map;

import org.apache.commons.lang3.StringUtils;
import org.jboss.jandex.AnnotationTarget;

import com.github.sarxos.ha.api.SensorDeviceClass;


/**
 * A sensor or a number declares a unit that Home Assistant does not accept for its device class,
 * for example {@code deviceClass = VOLUME} with {@code unit = "cm"}. Home Assistant would refuse it.
 */
@SuppressWarnings("serial")
public final class IncompatibleUnitException extends ModelException {

	/**
	 * Unit of an entity that declares none.
	 */
	private static final String NO_UNIT = "";

	/**
	 * Creates the exception.
	 *
	 * @param member the field or method that declares the entity
	 * @param deviceClass the declared device class
	 * @param unit the declared unit, empty when none
	 */
	public IncompatibleUnitException(
		final AnnotationTarget member,
		final SensorDeviceClass deviceClass,
		final String unit) {

		super(message(member, deviceClass, unit));
	}

	/**
	 * Makes the message.
	 *
	 * @param member the field or method that declares the entity
	 * @param deviceClass the declared device class
	 * @param unit the declared unit, empty when none
	 * @return Message that names the entity and the units Home Assistant accepts
	 */
	private static String message(
		final AnnotationTarget member,
		final SensorDeviceClass deviceClass,
		final String unit) {

		final var entity = describe(member);
		final var declaredUnit = describeUnit(unit);
		final var solution = describeSolution(deviceClass);
		final var values = Map.of(
			"entity", entity,
			"deviceClass", deviceClass,
			"declaredUnit", declaredUnit,
			"solution", solution);

		return substitute("""
			Entity ${entity} has device class ${deviceClass}, which Home Assistant does not accept \
			${declaredUnit}. ${solution}""", values);
	}

	/**
	 * Describes how to correct the unit. A text, for example a date, never has a unit, so the
	 * configured units are not an option for it.
	 *
	 * @param deviceClass the declared device class
	 * @return Full sentences with the units that the device class accepts
	 */
	private static String describeSolution(final SensorDeviceClass deviceClass) {

		if (deviceClass.isText()) {
			return "Remove the unit, or change the device class.";
		}

		final var units = deviceClass
			.units()
			.stream()
			.filter(StringUtils::isNotBlank)
			.collect(joining(", "));
		final var isUnitOptional = deviceClass.accepts(NO_UNIT);
		final var values = Map.of(
			"units", units,
			"property", NON_STANDARD_UNITS);

		// The classes without any unit, for example the pH.

		if (units.isEmpty()) {
			return substitute("""
				Remove the unit, or change the device class. If your Home Assistant accepts this unit, \
				add it to ${property} in the configuration.""", values);
		}

		// The classes where the unit can be left out, for example the power factor.

		if (isUnitOptional) {
			return substitute("""
				Set the unit to one of ${units}, or remove it, or change the device class. \
				If your Home Assistant knows another unit, add it to ${property} in the configuration.""", values);
		}

		return substitute("""
			Set the unit to one of ${units}, or change the device class. \
			If your Home Assistant knows another unit, add it to ${property} in the configuration.""", values);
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
