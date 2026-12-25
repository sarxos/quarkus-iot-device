package com.github.sarxos.ha.deployment.utils;

import static org.jboss.jandex.Type.Kind.PRIMITIVE;

import org.jboss.jandex.MethodParameterInfo;
import org.jboss.jandex.PrimitiveType;
import org.jboss.jandex.Type;


/**
 * Small checks of Jandex types, shared by the rules and the descriptors.
 *
 * @author Bartosz Firyn (sarxos)
 */
public final class TypeUtils {

	private TypeUtils() {
		// Utility class with static methods only, never instantiated.
	}

	/**
	 * Tells whether a parameter has a primitive type, for example {@code double}. Such a parameter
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
