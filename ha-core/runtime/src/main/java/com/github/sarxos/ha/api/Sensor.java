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
 * On a {@code State<T>} field of a device, the device sets the value. On a method of a device, or
 * on a method of an interface the device implements, the framework calls the method every
 * {@link #every()} and publishes the result. The method must have no parameters. A {@code default}
 * method of an interface adds the entity to every device that implements the interface (mixin).
 *
 * @author Bartosz Firyn (sarxos)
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
	 * How often the framework calls a sensor method, for example {@code 60s}, {@code 5m} or
	 * {@code PT1H}. The format is the same as in {@code @Scheduled(every = ...)}. The period is
	 * rounded down to whole tick periods ({@code ha.tick.period}). Only for methods - a field must
	 * not set it.
	 *
	 * @return Period between calls, empty for a field
	 */
	@Nonbinding
	String every() default "";
}
