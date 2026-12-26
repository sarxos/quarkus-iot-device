package com.github.sarxos.ha.deployment.utils;

import org.jboss.jandex.DotName;

import io.quarkus.deployment.builditem.nativeimage.ReflectiveClassBuildItem;


/**
 * Creates registrations of classes for reflection in a native image.
 */
public final class ReflectionUtils {

	private ReflectionUtils() {
		// Utility class, no instances.
	}

	/**
	 * Creates the registration of a class that the framework only loads by name. A native image
	 * finds by name only the registered classes. Constructors, methods and fields are not
	 * registered, because the framework does not use them with reflection.
	 *
	 * @param type the name of the class
	 * @param reason why the class is registered
	 * @return Reflection registration
	 */
	public static ReflectiveClassBuildItem toClassLoadedByName(final DotName type, final String reason) {

		final var className = type.toString();

		return ReflectiveClassBuildItem
			.builder(className)
			.constructors(false)
			.reason(reason)
			.build();
	}
}
