package com.github.sarxos.ha.deployment.utils;

import static org.jboss.jandex.Type.Kind.PRIMITIVE;

import org.jboss.jandex.DotName;
import org.jboss.jandex.MethodParameterInfo;
import org.jboss.jandex.PrimitiveType;
import org.jboss.jandex.Type;


/**
 * Small checks of Jandex types, shared by the rules and the descriptors.
 */
public final class TypeUtils {

	/**
	 * Name of the class {@link String}.
	 */
	private static final DotName STRING = DotName.createSimple(String.class);

	private TypeUtils() {
		// Utility class with static methods only, never instantiated.
	}

	/**
	 * Checks whether a parameter has a primitive type, for example {@code double}. Such a parameter
	 * cannot take {@code null}.
	 *
	 * @param parameter the parameter of a method
	 * @return True for a primitive type, false for a class, an array or a type variable
	 */
	public static boolean isPrimitive(final MethodParameterInfo parameter) {
		return parameter
			.type()
			.kind() == PRIMITIVE;
	}

	/**
	 * Checks whether the type is {@link String}.
	 *
	 * @param type the type
	 * @return True for a text, false for any other type, also for an array of texts
	 */
	public static boolean isStringType(final Type type) {
		return STRING.equals(type.name());
	}

	/**
	 * Returns the boxed type of a primitive type, for example {@code Double} for {@code double}.
	 *
	 * @param type the type
	 * @return The boxed type, or the type itself when it is not primitive
	 */
	public static Type boxed(final Type type) {

		if (type.kind() != PRIMITIVE) {
			return type;
		}

		return PrimitiveType.box(type.asPrimitiveType());
	}
}
