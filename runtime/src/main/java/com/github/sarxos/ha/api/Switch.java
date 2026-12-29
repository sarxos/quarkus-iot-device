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
 * ON/OFF state controllable from Home Assistant. Home Assistant component {@code switch}.
 */
@Qualifier
@Documented
@Retention(RUNTIME)
@Target({ FIELD, METHOD, PARAMETER })
public @interface Switch {

	/**
	 * Human readable name visible in Home Assistant.
	 *
	 * @return Entity name
	 */
	@Nonbinding
	String name();

	/**
	 * Device class, which decides the icon.
	 *
	 * @return Device class, {@link SwitchDeviceClass#NONE} by default
	 */
	@Nonbinding
	SwitchDeviceClass deviceClass() default SwitchDeviceClass.NONE;

	/**
	 * Icon of the entity in Home Assistant. The names are at
	 * https://pictogrammers.com/library/mdi/. Examples:
	 * <ul>
	 * <li>{@code mdi:water-pump} - a pump</li>
	 * <li>{@code mdi:lightbulb} - a lamp</li>
	 * <li>{@code mdi:fan} - a fan</li>
	 * </ul>
	 * Home Assistant takes the first icon it finds, in this order:
	 * <ol>
	 * <li>the icon that the user set for the entity in Home Assistant</li>
	 * <li>this icon</li>
	 * <li>the icon of the device class, different for ON and OFF</li>
	 * <li>the default icon of a switch, when it has no device class, also different for ON and
	 * OFF</li>
	 * </ol>
	 * So this icon replaces the one that Home Assistant selects on its own, and it stays the same for
	 * ON and OFF.
	 *
	 * @return Icon as {@code prefix:name}, empty for the default icon of Home Assistant
	 */
	@Nonbinding
	String icon() default "";
}
