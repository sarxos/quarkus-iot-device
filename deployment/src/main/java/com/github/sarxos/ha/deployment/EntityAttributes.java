package com.github.sarxos.ha.deployment;

import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.IndexView;

import com.github.sarxos.ha.api.BinarySensorDeviceClass;
import com.github.sarxos.ha.api.NumericDeviceClass;
import com.github.sarxos.ha.api.NumericMode;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.SensorDeviceClass;
import com.github.sarxos.ha.api.StateClass;
import com.github.sarxos.ha.api.SwitchDeviceClass;


/**
 * Typed attributes of an entity annotation, with the defaults declared in the annotation applied.
 */
final class EntityAttributes {

	private static final String NAME = "name";
	private static final String MIN = "min";
	private static final String MAX = "max";
	private static final String STEP = "step";
	private static final String INITIAL = "initial";
	private static final String UNIT = "unit";
	private static final String DEVICE_CLASS = "deviceClass";
	private static final String STATE_CLASS = "stateClass";
	private static final String MODE = "mode";
	private static final String ICON = "icon";

	private final AnnotationInstance annotation;
	private final IndexView index;

	private EntityAttributes(final AnnotationInstance annotation, final IndexView index) {
		this.annotation = annotation;
		this.index = index;
	}

	/**
	 * Reads the attributes of an entity annotation.
	 *
	 * @param annotation the entity annotation
	 * @param index the index holding the annotation class, which declares the defaults
	 * @return Attributes of the entity annotation
	 */
	static EntityAttributes of(final AnnotationInstance annotation, final IndexView index) {
		return new EntityAttributes(annotation, index);
	}

	/**
	 * Returns the name of the entity visible in Home Assistant.
	 *
	 * @return Entity name
	 */
	String name() {
		return stringValue(NAME);
	}

	/**
	 * Returns the icon of a sensor, a binary sensor, a switch or a number. The annotations describe
	 * how Home Assistant selects an icon, see for example {@link Sensor#icon()}.
	 *
	 * @return Icon as {@code prefix:name}, empty when none
	 */
	String icon() {
		return stringValue(ICON);
	}

	/**
	 * Returns the lowest accepted value of a number.
	 *
	 * @return Minimum
	 */
	double min() {
		return doubleValue(MIN);
	}

	/**
	 * Returns the highest accepted value of a number.
	 *
	 * @return Maximum
	 */
	double max() {
		return doubleValue(MAX);
	}

	/**
	 * Returns the editor step of a number.
	 *
	 * @return Step
	 */
	double step() {
		return doubleValue(STEP);
	}

	/**
	 * Returns the initial value of a number.
	 *
	 * @return Initial value
	 */
	double initial() {
		return doubleValue(INITIAL);
	}

	/**
	 * Checks whether the annotation sets the initial value of a number, instead of relying on the
	 * default.
	 *
	 * @return True when the initial value is written in the annotation
	 */
	boolean isInitialDeclared() {

		final var declared = annotation.value(INITIAL);

		return declared != null;
	}

	/**
	 * Returns the unit of a sensor or a number.
	 *
	 * @return Unit, empty when none
	 */
	String unit() {
		return stringValue(UNIT);
	}

	/**
	 * Returns the device class of a sensor.
	 *
	 * @return Device class
	 */
	SensorDeviceClass sensorDeviceClass() {

		final var constant = enumValue(DEVICE_CLASS);

		return SensorDeviceClass.valueOf(constant);
	}

	/**
	 * Returns the device class of a binary sensor.
	 *
	 * @return Device class
	 */
	BinarySensorDeviceClass binarySensorDeviceClass() {

		final var constant = enumValue(DEVICE_CLASS);

		return BinarySensorDeviceClass.valueOf(constant);
	}

	/**
	 * Returns the device class of a number.
	 *
	 * @return Device class
	 */
	NumericDeviceClass numericDeviceClass() {

		final var constant = enumValue(DEVICE_CLASS);

		return NumericDeviceClass.valueOf(constant);
	}

	/**
	 * Returns the device class of a switch.
	 *
	 * @return Device class
	 */
	SwitchDeviceClass switchDeviceClass() {

		final var constant = enumValue(DEVICE_CLASS);

		return SwitchDeviceClass.valueOf(constant);
	}

	/**
	 * Returns the state class of a sensor.
	 *
	 * @return State class
	 */
	StateClass stateClass() {

		final var constant = enumValue(STATE_CLASS);

		return StateClass.valueOf(constant);
	}

	/**
	 * Returns the editor mode of a number.
	 *
	 * @return Editor mode
	 */
	NumericMode mode() {

		final var constant = enumValue(MODE);

		return NumericMode.valueOf(constant);
	}

	private String stringValue(final String name) {
		return annotation
			.valueWithDefault(index, name)
			.asString();
	}

	private String enumValue(final String name) {
		return annotation
			.valueWithDefault(index, name)
			.asEnum();
	}

	private double doubleValue(final String name) {
		return annotation
			.valueWithDefault(index, name)
			.asDouble();
	}
}
