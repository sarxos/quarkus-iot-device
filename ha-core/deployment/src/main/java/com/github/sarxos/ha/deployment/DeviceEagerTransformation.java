package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.HaDotNames.EAGER;
import static com.github.sarxos.ha.deployment.HaDotNames.HA_DEVICE;

import org.jboss.jandex.AnnotationTransformation;
import org.jboss.jandex.AnnotationTransformation.TransformationContext;
import org.jboss.jandex.ClassInfo;

import jakarta.enterprise.context.Eager;


/**
 * Adds {@link Eager} to each device class that does not have it. With {@link Eager}, the container
 * creates the device at start. Nothing must inject the device for this. The device is ready before
 * the observers of the startup event run.
 * <p>
 * Without {@link Eager}, the container creates the device on first use. Then the device and its
 * entities are not ready when the framework validates the model and announces the entities.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class DeviceEagerTransformation {

	private DeviceEagerTransformation() {
		// Man, it's boring to be static.
	}

	/**
	 * Creates the transformation. Jandex joins the two conditions with a logical and.
	 *
	 * @return Transformation for ArC
	 */
	static AnnotationTransformation create() {
		return AnnotationTransformation
			.forClasses()
			.whenClass(DeviceEagerTransformation::isDevice)
			.whenClass(DeviceEagerTransformation::isNotEager)
			.transform(DeviceEagerTransformation::addEager);
	}

	private static boolean isDevice(final ClassInfo clazz) {
		return clazz.hasDeclaredAnnotation(HA_DEVICE);
	}

	private static boolean isNotEager(final ClassInfo clazz) {

		final var eager = clazz.hasDeclaredAnnotation(EAGER);

		return !eager;
	}

	private static void addEager(final TransformationContext context) {
		context.add(Eager.class);
	}
}
