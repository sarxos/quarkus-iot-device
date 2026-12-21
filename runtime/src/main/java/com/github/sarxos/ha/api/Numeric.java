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
 * The initial value can be overridden with {@code ha.entities.<entity_id>.initial}.
 *
 * @author Bartosz Firyn (sarxos)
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
}
