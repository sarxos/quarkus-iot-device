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
 * <p>
 * It works like {@link Sensor}: on a field the device sets the value, or the framework samples a
 * {@link Source} with {@link Sampling}. On a method the framework calls the method, every period
 * with {@link Sampling} or when its inputs change with {@link Computing}.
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

	/**
	 * Icon of the entity in Home Assistant. The names are at
	 * https://pictogrammers.com/library/mdi/. Examples:
	 * <ul>
	 * <li>{@code mdi:laptop} - a laptop, for a computer that is in use</li>
	 * <li>{@code mdi:doorbell} - a doorbell, for somebody at the door</li>
	 * <li>{@code mdi:mailbox} - a mailbox, for new mail</li>
	 * </ul>
	 * Home Assistant takes the first icon it finds, in this order:
	 * <ol>
	 * <li>the icon that the user set for the entity in Home Assistant</li>
	 * <li>this icon</li>
	 * <li>the icon that Home Assistant selects by the device class and the current value</li>
	 * <li>the default icon of a binary sensor, when it has no device class</li>
	 * </ol>
	 * So this icon replaces the one that Home Assistant selects on its own, and it stays the same
	 * for ON and OFF. For example, a battery sensor with its own icon no longer displays an empty
	 * battery when the charge is low.
	 *
	 * @return Icon as {@code prefix:name}, empty for the icon of the device class
	 */
	@Nonbinding
	String icon() default "";
}
