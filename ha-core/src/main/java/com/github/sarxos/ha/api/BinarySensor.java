package com.github.sarxos.ha.api;

import static java.lang.annotation.ElementType.FIELD;
import static java.lang.annotation.ElementType.METHOD;
import static java.lang.annotation.ElementType.PARAMETER;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import jakarta.enterprise.util.Nonbinding;
import jakarta.inject.Qualifier;


/**
 * Read-only ON/OFF state, for example a fault indicator. Home Assistant component
 * {@code binary_sensor}.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Qualifier
@Documented
@Retention(RUNTIME)
@Target({ FIELD, METHOD, PARAMETER })
public @interface BinarySensor {

	/**
	 * Human readable name visible in Home Assistant.
	 *
	 * @return Entity name
	 */
	@Nonbinding
	String name();

	/**
	 * Device class, which decides the icon and the words used for ON and OFF.
	 *
	 * @return Device class, {@link BinarySensorDeviceClass#NONE} by default
	 */
	@Nonbinding
	BinarySensorDeviceClass deviceClass() default BinarySensorDeviceClass.NONE;
}
