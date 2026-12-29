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
 * Numeric parameter settable from Home Assistant, for example a threshold. Home Assistant component
 * {@code number}. Named {@code Numeric} to avoid a clash with {@link Number}.
 * <p>
 * The initial value can be overridden with {@code quarkus.iot-device.entities.<entity_id>.initial}.
 */
@Qualifier
@Documented
@Retention(RUNTIME)
@Target({ FIELD, METHOD, PARAMETER })
public @interface Numeric {

	/**
	 * Human readable name visible in Home Assistant.
	 *
	 * @return Entity name
	 */
	@Nonbinding
	String name();

	/**
	 * Unit of measurement, for example {@code s}.
	 *
	 * @return Unit, empty when the value has no unit
	 */
	@Nonbinding
	String unit() default "";

	/**
	 * Device class, which decides the icon and the accepted units. Home Assistant can display the
	 * number in another unit and convert it back, so a command for a whole number, for example of
	 * type {@link Integer}, is rounded when the number has a device class.
	 *
	 * @return Device class, {@link NumericDeviceClass#NONE} by default
	 */
	@Nonbinding
	NumericDeviceClass deviceClass() default NumericDeviceClass.NONE;

	/**
	 * Lowest accepted value, a finite number. Commands below it are rejected.
	 *
	 * @return Minimum value
	 */
	@Nonbinding
	double min() default 0;

	/**
	 * Highest accepted value, a finite number. Commands above it are rejected.
	 *
	 * @return Maximum value
	 */
	@Nonbinding
	double max() default 100;

	/**
	 * Step used by the Home Assistant editor.
	 *
	 * @return Step between values
	 */
	@Nonbinding
	double step() default 1;

	/**
	 * Value used at start, unless configured or restored from the broker.
	 *
	 * @return Initial value
	 */
	@Nonbinding
	double initial() default 0;

	/**
	 * Kind of editor visible in Home Assistant.
	 *
	 * @return Editor mode, {@link NumericMode#BOX} by default
	 */
	@Nonbinding
	NumericMode mode() default NumericMode.BOX;

	/**
	 * Icon of the entity in Home Assistant. The names are at
	 * https://pictogrammers.com/library/mdi/. Examples:
	 * <ul>
	 * <li>{@code mdi:timer-outline} - a timer, for the longest time of work</li>
	 * <li>{@code mdi:thermometer} - a thermometer, for a temperature limit</li>
	 * <li>{@code mdi:brightness-6} - a sun, for the brightness of a lamp</li>
	 * </ul>
	 * Home Assistant takes the first icon it finds, in this order:
	 * <ol>
	 * <li>the icon that the user set for the entity in Home Assistant</li>
	 * <li>this icon</li>
	 * <li>the icon of the device class</li>
	 * <li>the default icon of a number, when it has no device class</li>
	 * </ol>
	 * So this icon replaces the one that Home Assistant selects on its own, and it stays the same for
	 * every value.
	 *
	 * @return Icon as {@code prefix:name}, empty for the default icon of Home Assistant
	 */
	@Nonbinding
	String icon() default "";
}
