package com.github.sarxos.ha.deployment;

import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.ClassInfo;

import com.github.sarxos.ha.api.HaDevice;

import io.quarkus.builder.item.MultiBuildItem;


/**
 * A class annotated with {@link HaDevice}.
 *
 * @author Bartosz Firyn (sarxos)
 */
public final class DeviceClassBuildItem extends MultiBuildItem {

	private final ClassInfo type;
	private final String id;
	private final AnnotationInstance annotation;

	/**
	 * Creates the build item.
	 *
	 * @param type the device class
	 * @param id device identifier, declared or derived from the class name
	 * @param annotation the {@link HaDevice} annotation of the class
	 */
	public DeviceClassBuildItem(final ClassInfo type, final String id, final AnnotationInstance annotation) {
		this.type = type;
		this.id = id;
		this.annotation = annotation;
	}

	/**
	 * Returns the device class.
	 *
	 * @return Device class
	 */
	public ClassInfo type() {
		return type;
	}

	/**
	 * Returns the device identifier.
	 *
	 * @return Device identifier
	 */
	public String id() {
		return id;
	}

	/**
	 * Returns the {@link HaDevice} annotation of the device class.
	 *
	 * @return Device annotation
	 */
	public AnnotationInstance annotation() {
		return annotation;
	}
}
