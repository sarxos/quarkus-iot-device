package com.github.sarxos.ha.deployment.errors;

import static java.util.stream.Collectors.joining;
import static org.apache.commons.lang3.StringUtils.capitalize;

import java.util.List;

import org.jboss.jandex.FieldInfo;
import org.jboss.jandex.MethodInfo;
import org.jboss.jandex.MethodParameterInfo;
import org.jboss.jandex.Type;


/**
 * A type does not fit the entity. It is a field with a value type that its kind cannot hold, for
 * example {@code State<Boolean>} with {@code @Numeric}. Or it is an observer of a change, or a
 * parameter of a reducer, with a value type the entity never has.
 *
 * @author Bartosz Firyn (sarxos)
 */
@SuppressWarnings("serial")
public final class EntityTypeMismatchException extends ModelException {

	private EntityTypeMismatchException(final String message) {
		super(message);
	}

	/**
	 * Creates the exception for an entity field.
	 *
	 * @param field the entity field
	 * @param annotation simple name of the entity annotation, for example {@code Numeric}
	 * @param accepted value types the entity kind can hold
	 * @return New exception
	 */
	public static EntityTypeMismatchException field(
		final FieldInfo field,
		final String annotation,
		final List<Class<?>> accepted) {

		final var entity = describe(field);
		final var declared = field.type();
		final var type = describe(declared);
		final var states = describeStates(accepted);

		return new EntityTypeMismatchException("""
			Entity %s is declared as %s, but @%s accepts only %s. \
			Change the type of the field, or use another entity annotation.""".formatted(
			entity,
			type,
			annotation,
			states));
	}

	/**
	 * Creates the exception for an entity method.
	 *
	 * @param method the entity method
	 * @param annotation simple name of the entity annotation, for example {@code Sensor}
	 * @param accepted value types the entity kind can hold
	 * @return New exception
	 */
	public static EntityTypeMismatchException method(
		final MethodInfo method,
		final String annotation,
		final List<Class<?>> accepted) {

		final var entity = describe(method);
		final var returned = method.returnType();
		final var type = describe(returned);
		final var types = describeTypes(accepted);

		return new EntityTypeMismatchException("""
			Entity %s returns %s, but @%s accepts only %s, or their primitive types. \
			Change the return type of the method, or use another entity annotation.""".formatted(
			entity,
			type,
			annotation,
			types));
	}

	/**
	 * Creates the exception for an observer.
	 *
	 * @param parameter the observed event parameter
	 * @param entityId the observed entity identifier
	 * @param observed value type in the event parameter
	 * @param actual value type of the entity
	 * @return New exception
	 */
	public static EntityTypeMismatchException observer(
		final MethodParameterInfo parameter,
		final String entityId,
		final Type observed,
		final Type actual) {

		final var observer = describe(parameter);
		final var observedType = describe(observed);
		final var actualType = describe(actual);

		return new EntityTypeMismatchException("""
			Observer %s receives Changed<%s> for entity '%s', but the entity holds %s values, \
			so the observer would never be called. \
			Declare the parameter as Changed<%s>.""".formatted(
			observer,
			observedType,
			entityId,
			actualType,
			actualType));
	}

	/**
	 * Creates the exception for a reducer parameter with a type the entity never has.
	 *
	 * @param parameter the parameter of the reducer method
	 * @param entityId the entity identifier in {@code @Entity}
	 * @param actual value type of the entity
	 * @return New exception
	 */
	public static EntityTypeMismatchException reducerInput(
		final MethodParameterInfo parameter,
		final String entityId,
		final Type actual) {

		final var input = capitalize(describeParameter(parameter));
		final var parameterType = describe(parameter.type());
		final var entityType = describe(actual);

		return new EntityTypeMismatchException("""
			%s has type %s, but entity '%s' has values of type %s. Change the type of the \
			parameter to %s, or to its primitive type to wait for the first value.""".formatted(
			input,
			parameterType,
			entityId,
			entityType,
			entityType));
	}

	private static String describeTypes(final List<Class<?>> types) {
		return types
			.stream()
			.map(Class::getSimpleName)
			.collect(joining(", "));
	}

	private static String describeStates(final List<Class<?>> types) {
		return types
			.stream()
			.map(EntityTypeMismatchException::describeState)
			.collect(joining(", "));
	}

	private static String describeState(final Class<?> type) {

		final var name = type.getSimpleName();

		return "State<" + name + ">";
	}
}
