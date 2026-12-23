package com.github.sarxos.ha.runtime;

import static java.lang.annotation.ElementType.TYPE;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import jakarta.enterprise.util.Nonbinding;
import jakarta.interceptor.InterceptorBinding;


/**
 * Interceptor binding of a device class with sensor methods. The build adds it to the class, the
 * author never writes it. It binds {@link SensorMethodInterceptor} to all methods of the device,
 * also to the default methods of mixins, which a method-level binding does not reach in ArC.
 * <p>
 * The members tell the interceptor which methods are sensors. The {@code methods} and
 * {@code entities} arrays have the same length: the method at index {@code i} is the sensor with
 * the entity id at index {@code i}. All members are {@link Nonbinding}, so one interceptor serves
 * all devices.
 *
 * @author Bartosz Firyn (sarxos)
 */
@InterceptorBinding
@Retention(RUNTIME)
@Target(TYPE)
public @interface SensorMethodBinding {

	/**
	 * Returns the id of the device.
	 *
	 * @return Device id
	 */
	@Nonbinding
	String device() default "";

	/**
	 * Returns the names of the sensor methods, all without parameters.
	 *
	 * @return Method names
	 */
	@Nonbinding
	String[] methods() default {};

	/**
	 * Returns the entity ids of the sensor methods, in the order of {@link #methods()}.
	 *
	 * @return Entity ids
	 */
	@Nonbinding
	String[] entities() default {};
}
