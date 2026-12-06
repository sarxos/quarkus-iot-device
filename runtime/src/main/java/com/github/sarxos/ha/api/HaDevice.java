package com.github.sarxos.ha.api;

import static java.lang.annotation.ElementType.TYPE;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import jakarta.enterprise.context.Eager;
import jakarta.inject.Singleton;


/**
 * Marks a class as a Home Assistant device. Entities are declared as injected {@link State} fields
 * annotated with {@link Sensor}, {@link BinarySensor}, {@link Switch} or {@link Numeric}.
 *
 * <pre>
 * &#64;HaDevice(name = "Beczkochron", manufacturer = "DIY", model = "BeczkoChron v1")
 * public class Beczkochron {
 *
 * 	&#64;Switch(name = "Pompa")
 * 	State&lt;Boolean&gt; pump;
 * }
 * </pre>
 *
 * The extension adds two annotations to every device class at build time, so the class does not
 * declare them:
 * <ul>
 * <li>{@link Singleton}, when the class declares no scope. Fields are read directly, so no client
 * proxy is allowed. Do not declare another scope.</li>
 * <li>{@link Eager}, so the container creates the device at start and its entities are registered
 * before the validation and before transports announce them.</li>
 * </ul>
 *
 * @author Bartosz Firyn (sarxos)
 */
@Documented
@Retention(RUNTIME)
@Target(TYPE)
public @interface HaDevice {

	/**
	 * Device identifier, part of topics and unique identifiers.
	 *
	 * @return Device identifier, the class simple name in snake case when empty
	 */
	String id() default "";

	/**
	 * Human readable name visible in Home Assistant.
	 *
	 * @return Device name
	 */
	String name();

	/**
	 * Manufacturer visible in Home Assistant.
	 *
	 * @return Manufacturer, empty to hide it
	 */
	String manufacturer() default "";

	/**
	 * Model visible in Home Assistant.
	 *
	 * @return Model, empty to hide it
	 */
	String model() default "";
}
