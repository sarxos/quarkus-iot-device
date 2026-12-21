package com.github.sarxos.ha.runtime;

import static java.lang.annotation.ElementType.TYPE_USE;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;


/**
 * The value must be a web origin, as a browser sends it in the {@code Origin} header - the scheme
 * {@code http} or {@code https}, a host and an optional port, for example
 * {@code https://ha.example.com} or {@code http://192.168.1.50:8080}. A user, a path, a query and
 * a fragment are not allowed. A null value is valid.
 *
 * @author Bartosz Firyn (sarxos)
 * @see WebOriginValidator
 */
@Documented
@Target(TYPE_USE)
@Retention(RUNTIME)
@Constraint(validatedBy = WebOriginValidator.class)
public @interface WebOrigin {

	/**
	 * Message when the value is not a web origin.
	 *
	 * @return The message
	 */
	String message() default """
		The value '${validatedValue}' is not a web origin. An origin is a scheme, a host and an \
		optional port, without a path, for example https://ha.example.com.""";

	/**
	 * Validation groups of the constraint.
	 *
	 * @return The groups
	 */
	Class<?>[] groups() default {};

	/**
	 * Payload of the constraint.
	 *
	 * @return The payload
	 */
	Class<? extends Payload>[] payload() default {};
}
