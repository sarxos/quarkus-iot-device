package com.github.sarxos.ha.deployment.errors;

import static java.util.stream.Collectors.joining;

import org.jboss.jandex.ClassInfo;
import org.jboss.jandex.FieldInfo;
import org.jboss.jandex.MethodParameterInfo;
import org.jboss.jandex.ParameterizedType;
import org.jboss.jandex.Type;

import jakarta.enterprise.inject.spi.DefinitionException;


/**
 * Error in the device model found at build time. Each kind of error has its own subclass, so tests
 * and tools can tell them apart, and its message names the class and the member to fix.
 *
 * @author Bartosz Firyn (sarxos)
 */
@SuppressWarnings("serial")
public abstract class ModelException extends DefinitionException {

	/**
	 * Creates the exception.
	 *
	 * @param message full sentences saying what is wrong, where, and what to change
	 */
	protected ModelException(final String message) {
		super(message);
	}

	/**
	 * Describes a field for messages, for example {@code com.example.Lamp#lamp}.
	 *
	 * @param field the field
	 * @return Class and field name
	 */
	protected static String describe(final FieldInfo field) {

		final var owner = owner(field).name();

		return owner + "#" + field.name();
	}

	/**
	 * Returns the class declaring a field.
	 *
	 * @param field the field
	 * @return Declaring class
	 */
	protected static ClassInfo owner(final FieldInfo field) {
		return field.declaringClass();
	}

	/**
	 * Describes the method of a parameter for messages, for example
	 * {@code com.example.LampController#onLamp()}.
	 *
	 * @param parameter the method parameter
	 * @return Class and method name
	 */
	protected static String describe(final MethodParameterInfo parameter) {

		final var method = parameter.method();
		final var owner = method
			.declaringClass()
			.name();

		return owner + "#" + method.name() + "()";
	}

	/**
	 * Describes a type for messages without package names, for example {@code State<Boolean>}.
	 *
	 * @param type the type
	 * @return Type as written in the source code
	 */
	protected static String describe(final Type type) {
		return switch (type.kind()) {
			case CLASS -> simpleName(type);
			case PARAMETERIZED_TYPE -> describe(type.asParameterizedType());
			default -> type.toString();
		};
	}

	private static String describe(final ParameterizedType type) {

		final var name = simpleName(type);
		final var arguments = type
			.arguments()
			.stream()
			.map(ModelException::describe)
			.collect(joining(", "));

		return name + "<" + arguments + ">";
	}

	private static String simpleName(final Type type) {
		return type
			.name()
			.withoutPackagePrefix();
	}
}
