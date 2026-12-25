package com.github.sarxos.ha.deployment;

import java.lang.constant.ClassDesc;
import java.util.Collection;
import java.util.List;

import org.jboss.jandex.DotName;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.runtime.ChangeTypes;

import io.quarkus.gizmo2.ClassOutput;
import io.quarkus.gizmo2.GenericType;
import io.quarkus.gizmo2.Gizmo;
import io.quarkus.gizmo2.TypeArgument;
import jakarta.enterprise.util.TypeLiteral;


/**
 * Generates the type literal of {@code Changed<V>} for each value type {@code V} of the entities.
 * Each generated class is what the compiler makes from this source:
 *
 * <pre>
 * public final class Changed_com_example_Heater extends TypeLiteral&lt;Changed&lt;Heater&gt;&gt; {
 * }
 * </pre>
 *
 * The type argument lives only in the generic signature of the class, which
 * {@link TypeLiteral} reads to know the event type. The runtime finds the class by its name, see
 * {@link ChangeTypes}.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class ChangeLiteralGenerator {

	private ChangeLiteralGenerator() {
		// One generator method, nothing to keep.
	}

	/**
	 * Generates the literals of the value types.
	 *
	 * @param output where the generated classes go
	 * @param valueTypes the value types of the entities, each one once
	 * @return The binary names of the generated literals
	 */
	static List<String> generate(final ClassOutput output, final Collection<DotName> valueTypes) {

		final var gizmo = Gizmo.create(output);

		return valueTypes
			.stream()
			.map(valueType -> generate(gizmo, valueType))
			.toList();
	}

	/**
	 * Generates the literal of one value type.
	 *
	 * @param gizmo the class generator
	 * @param valueType the binary name of the value type
	 * @return The binary name of the generated literal
	 */
	private static String generate(final Gizmo gizmo, final DotName valueType) {

		final var name = ChangeTypes.literalName(valueType.toString());
		final var value = ClassDesc.of(valueType.toString());
		final var changed = GenericType.ofClass(Changed.class, TypeArgument.of(value));
		final var literal = GenericType.ofClass(TypeLiteral.class, TypeArgument.ofExact(changed));

		gizmo.class_(ClassDesc.of(name), creator -> {
			creator.public_();
			creator.final_();
			creator.extends_(literal);
			creator.defaultConstructor();
		});

		return name;
	}
}
