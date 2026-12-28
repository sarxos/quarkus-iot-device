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
 * Read-only measurement, for example a liquid level. Home Assistant component {@code sensor}.
 * <p>
 * On a {@code State<T>} field of a device, the device sets the value. With {@link Sampling} and
 * {@link Source#of(java.util.function.Function)} as the initial value, the framework samples a bean
 * instead.
 * <p>
 * On a method of a device, or on a method of an interface the device implements, the framework
 * calls the method and publishes the result. The method must have no parameters. A
 * {@code default} method of an interface adds the entity to every device that implements the
 * interface (mixin). A method with {@link Sampling} is a sampling sensor, which the framework
 * calls every period, for example to read a value from hardware. A method with {@link Computing}
 * is a computed sensor. Its value comes from other entities of the device, for example a volume
 * calculated from a level. A call of a sensor method from any other place returns the last value
 * of the entity.
 */
@Qualifier
@Documented
@Retention(RUNTIME)
@Target({ FIELD, METHOD, PARAMETER })
public @interface Sensor {

	/**
	 * Human readable name visible in Home Assistant.
	 *
	 * @return Entity name
	 */
	@Nonbinding
	String name();

	/**
	 * Unit of measurement, for example {@code cm}.
	 *
	 * @return Unit, empty when the value has no unit
	 */
	@Nonbinding
	String unit() default "";

	/**
	 * Device class, which decides the icon and the accepted units.
	 *
	 * @return Device class, {@link SensorDeviceClass#NONE} by default
	 */
	@Nonbinding
	SensorDeviceClass deviceClass() default SensorDeviceClass.NONE;

	/**
	 * State class. Home Assistant keeps long term statistics only for sensors that have one.
	 *
	 * @return State class, {@link StateClass#NONE} by default
	 */
	@Nonbinding
	StateClass stateClass() default StateClass.NONE;

	/**
	 * Icon of the entity in Home Assistant. The names are at
	 * https://pictogrammers.com/library/mdi/. Examples:
	 * <ul>
	 * <li>{@code mdi:cpu-64-bit} - a processor, for the system load</li>
	 * <li>{@code mdi:memory} - a memory chip, for the free memory</li>
	 * <li>{@code mdi:clock-outline} - a clock, for the uptime</li>
	 * </ul>
	 * Home Assistant takes the first icon it finds, in this order:
	 * <ol>
	 * <li>the icon that the user set for the entity in Home Assistant</li>
	 * <li>this icon</li>
	 * <li>the icon that Home Assistant selects by the device class and the current value</li>
	 * <li>the default icon of a sensor, when it has no device class</li>
	 * </ol>
	 * So this icon replaces the one that Home Assistant selects on its own, and it stays the same
	 * for every value. For example, a battery sensor with its own icon no longer displays the
	 * charge level in the icon.
	 *
	 * @return Icon as {@code prefix:name}, empty for the icon of the device class
	 */
	@Nonbinding
	String icon() default "";
}
