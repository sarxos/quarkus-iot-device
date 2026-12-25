package com.github.sarxos.ha.deployment.errors;

import static java.util.stream.Collectors.joining;

import java.util.Collection;

import org.jboss.jandex.AnnotationTarget;
import org.jboss.jandex.ClassInfo;
import org.jboss.jandex.DotName;
import org.jboss.jandex.MethodInfo;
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
	 * Describes a field or a method for messages, for example {@code com.example.Lamp#lamp} or
	 * {@code com.example.Lamp#uptime()}.
	 *
	 * @param member the field or method
	 * @return Class and member name
	 */
	protected static String describe(final AnnotationTarget member) {

		final var owner = owner(member).name();
		final var name = memberName(member);

		return owner + "#" + name;
	}

	/**
	 * Describes the method of a parameter for messages, for example
	 * {@code com.example.LampController#onLamp()}.
	 *
	 * @param parameter the method parameter
	 * @return Class and method name
	 */
	protected static String describe(final MethodParameterInfo parameter) {

		final MethodInfo method = parameter.method();

		return describe(method);
	}

	/**
	 * Describes one parameter of a method for messages, for example {@code parameter level of
	 * com.example.Tank#tankState()}. A class compiled without {@code -parameters} has no names of
	 * parameters, so the position is used instead, counted from 1.
	 *
	 * @param parameter the method parameter
	 * @return Parameter name or position, and the method
	 */
	protected static String describeParameter(final MethodParameterInfo parameter) {

		final var method = describe(parameter);
		final var name = parameter.name();

		if (name == null) {
			final var position = parameter.position() + 1;
			return "parameter %s of %s".formatted(position, method);
		} else {
			return "parameter %s of %s".formatted(name, method);
		}
	}

	/**
	 * Describes the names of classes for messages without package names, for example
	 * {@code Idle, Heating}.
	 *
	 * @param names the names of classes
	 * @return Simple names separated with commas, in the given order
	 */
	protected static String describeClasses(final Collection<DotName> names) {
		return names
			.stream()
			.map(ModelException::describe)
			.collect(joining(", "));
	}

	/**
	 * Describes a class for messages without the package name, as written in the source code,
	 * for example {@code Heater.Idle}.
	 *
	 * @param name the name of the class
	 * @return Simple name, with nested classes after their enclosing classes
	 */
	protected static String describe(final DotName name) {
		return name
			.withoutPackagePrefix()
			.replace('$', '.');
	}

	/**
	 * Returns the class declaring a field or a method.
	 *
	 * @param member the field or method
	 * @return Declaring class
	 */
	protected static ClassInfo owner(final AnnotationTarget member) {
		return switch (member.kind()) {
			case FIELD -> member
				.asField()
				.declaringClass();
			case METHOD -> member
				.asMethod()
				.declaringClass();
			default -> throw new IllegalArgumentException("Not a field nor a method: " + member);
		};
	}

	private static String memberName(final AnnotationTarget member) {
		return switch (member.kind()) {
			case FIELD -> member
				.asField()
				.name();
			case METHOD -> member
				.asMethod()
				.name() + "()";
			default -> throw new IllegalArgumentException("Not a field nor a method: " + member);
		};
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
