package com.github.sarxos.ha.deployment;

import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.IndexView;

import com.github.sarxos.ha.api.SensorDeviceClass;


/**
 * Typed attributes of an entity annotation, with the defaults declared in the annotation applied.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class EntityAttributes {

	private static final String MIN = "min";
	private static final String MAX = "max";
	private static final String STEP = "step";
	private static final String INITIAL = "initial";
	private static final String UNIT = "unit";
	private static final String DEVICE_CLASS = "deviceClass";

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
	 * Tells whether the annotation sets the initial value of a number, instead of relying on the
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
		return annotation
			.valueWithDefault(index, UNIT)
			.asString();
	}

	/**
	 * Returns the device class of a sensor.
	 *
	 * @return Device class
	 */
	SensorDeviceClass sensorDeviceClass() {

		final var constant = annotation
			.valueWithDefault(index, DEVICE_CLASS)
			.asEnum();

		return SensorDeviceClass.valueOf(constant);
	}

	private double doubleValue(final String name) {
		return annotation
			.valueWithDefault(index, name)
			.asDouble();
	}
}
