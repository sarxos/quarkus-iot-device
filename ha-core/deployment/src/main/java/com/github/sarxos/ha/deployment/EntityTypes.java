package com.github.sarxos.ha.deployment;

import static org.jboss.jandex.Type.Kind.CLASS;
import static org.jboss.jandex.Type.Kind.PARAMETERIZED_TYPE;

import java.util.Optional;

import org.jboss.jandex.DotName;
import org.jboss.jandex.Type;


/**
 * Reads value types out of generic types such as {@code State<Double>} and
 * {@code Changed<Boolean>}.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class EntityTypes {

	private EntityTypes() {
		// Utils.
	}

	/**
	 * Returns the class argument of a generic type with one type argument, for example
	 * {@code Double} for {@code State<Double>}. Result is empty for another raw type, for a raw
	 * use without type argument, for a wildcard and for a type variable.
	 *
	 * @param type the generic type
	 * @param raw the expected raw type, for example {@code State}
	 * @return The class argument, empty when there is none
	 */
	static Optional<Type> valueOf(final Type type, final DotName raw) {

		if (type.kind() != PARAMETERIZED_TYPE) {
			return Optional.empty();
		}

		final var parameterized = type.asParameterizedType();

		if (!raw.equals(parameterized.name())) {
			return Optional.empty();
		}

		final var argument = parameterized
			.arguments()
			.getFirst();

		if (argument.kind() != CLASS) {
			return Optional.empty();
		}

		return Optional.of(argument);
	}
}
