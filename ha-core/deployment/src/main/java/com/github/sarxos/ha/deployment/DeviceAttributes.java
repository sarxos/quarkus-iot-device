package com.github.sarxos.ha.deployment;

import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.IndexView;

import com.github.sarxos.ha.api.HaDevice;


/**
 * Typed attributes of a {@link HaDevice} annotation, with the defaults declared in the annotation
 * applied.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class DeviceAttributes {

	private static final String NAME = "name";
	private static final String MANUFACTURER = "manufacturer";
	private static final String MODEL = "model";

	private final AnnotationInstance annotation;
	private final IndexView index;

	private DeviceAttributes(final AnnotationInstance annotation, final IndexView index) {
		this.annotation = annotation;
		this.index = index;
	}

	/**
	 * Reads the attributes of a device annotation.
	 *
	 * @param annotation the {@link HaDevice} annotation
	 * @param index the index holding the annotation class, which declares the defaults
	 * @return Attributes of the device annotation
	 */
	static DeviceAttributes of(final AnnotationInstance annotation, final IndexView index) {
		return new DeviceAttributes(annotation, index);
	}

	/**
	 * Returns the name of the device visible in Home Assistant.
	 *
	 * @return Device name
	 */
	String name() {
		return stringValue(NAME);
	}

	/**
	 * Returns the manufacturer of the device.
	 *
	 * @return Manufacturer, empty when none
	 */
	String manufacturer() {
		return stringValue(MANUFACTURER);
	}

	/**
	 * Returns the model of the device.
	 *
	 * @return Model, empty when none
	 */
	String model() {
		return stringValue(MODEL);
	}

	private String stringValue(final String name) {
		return annotation
			.valueWithDefault(index, name)
			.asString();
	}
}
