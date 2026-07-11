package com.github.sarxos.ha.api;

import static java.lang.annotation.ElementType.TYPE;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import io.quarkus.runtime.Startup;
import jakarta.inject.Singleton;


/**
 * Marks a class as a Home Assistant device. Entities are declared as injected {@link State} fields
 * annotated with {@link Sensor}, {@link BinarySensor}, {@link Switch} or {@link Numeric}.
 *
 * <pre>
 * &#64;Startup
 * &#64;Singleton
 * &#64;HaDevice(name = "Beczkochron", manufacturer = "DIY", model = "BeczkoChron v1")
 * public class Beczkochron {
 *
 * 	&#64;Switch(name = "Pompa")
 * 	State&lt;Boolean&gt; pump;
 * }
 * </pre>
 *
 * The device must be a {@link Singleton}, because fields are read directly and no client proxy is
 * allowed. It should also be {@link Startup}, so that its entities are registered before transports
 * announce them.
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
