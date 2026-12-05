package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.HaDotNames.STATE;
import static org.jboss.jandex.Type.Kind.CLASS;
import static org.jboss.jandex.Type.Kind.PARAMETERIZED_TYPE;
import static org.jboss.jandex.Type.Kind.PRIMITIVE;

import java.util.Optional;

import org.jboss.jandex.DotName;
import org.jboss.jandex.MethodInfo;
import org.jboss.jandex.PrimitiveType;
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
	 * Returns the value type of an entity:
	 * <ul>
	 * <li>for a field, the type argument of {@code State}, for example {@code Double} for
	 * {@code State<Double>},</li>
	 * <li>for a method, the return type, with a primitive type boxed, for example {@code Long} for
	 * {@code long}.</li>
	 * </ul>
	 *
	 * @param entity the entity
	 * @return The value type, empty when a field has no class argument of {@code State}
	 */
	static Optional<Type> valueOf(final EntityBuildItem entity) {

		if (entity.isMethod()) {
			return Optional.of(returnType(entity.method()));
		}

		final var type = entity
			.field()
			.type();

		return valueOf(type, STATE);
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

	/**
	 * Returns the return type of a method, with a primitive type boxed. Other types, also
	 * {@code void}, come as declared.
	 */
	private static Type returnType(final MethodInfo method) {

		final var type = method.returnType();

		if (type.kind() != PRIMITIVE) {
			return type;
		}

		return PrimitiveType.box(type.asPrimitiveType());
	}
}
