package com.github.sarxos.ha.processor;

import static java.util.stream.Collectors.joining;
import static org.apache.commons.lang3.StringUtils.isEmpty;

import java.util.List;
import java.util.Map;

import org.apache.commons.text.StringSubstitutor;


/**
 * Writes the source code of a device metamodel. The metamodel is one top-level class with nested
 * classes as namespaces. Today the only namespace is {@code Entities}:
 *
 * <pre>
 * public final class BeczkochronMeta {
 *     public static final class Entities {
 *         public static final String LIQUID_LEVEL = "liquid_level";
 *     }
 * }
 * </pre>
 *
 * @author Bartosz Firyn (sarxos)
 */
final class MetamodelSource {

	/**
	 * The template of the whole class. Placeholders:
	 * <ul>
	 * <li>{@code package} - the package line, empty for the unnamed package,</li>
	 * <li>{@code device} - the javadoc reference to the device class, for example
	 * {@code Garden.Soil},</li>
	 * <li>{@code source} - the qualified name of the device class,</li>
	 * <li>{@code processor} - the name of the processor class,</li>
	 * <li>{@code class} - the simple name of the metamodel class,</li>
	 * <li>{@code constants} - the source code of all entity constants, a blank line between them.</li>
	 * </ul>
	 */
	private static final String CLASS = """
		${package}

		import javax.annotation.processing.Generated;


		/**
		 * Metamodel for the device {@link ${device}}, with the identifiers of its entities.
		 * <p>
		 * The annotation processor generates this class from {@link ${device}} when javac
		 * compiles the device. Do not edit this class, because the next compilation overwrites
		 * every change. To change the metamodel, change the device class.
		 *
		 * @see ${device}
		 */
		@Generated(
			value = "${processor}",
			comments = "Generated from ${source}")
		public final class ${class} {

			/**
			 * Identifiers of the device entities. Use them in {@code @Entity(...)} and in tests.
			 */
			public static final class Entities {

				${constants}
			
				private Entities() {
					// Holds constants only, never instantiated.
				}
			}

			private ${class}() {
				// Holds namespaces only, never instantiated.
			}
		}
		""";

	/**
	 * The template of one entity constant. Placeholders:
	 * <ul>
	 * <li>{@code kind} - the entity kind, for example {@code Sensor},</li>
	 * <li>{@code member} - the javadoc reference to the member that declares the entity,</li>
	 * <li>{@code name} - the constant name,</li>
	 * <li>{@code id} - the entity identifier.</li>
	 * </ul>
	 */
	private static final String CONSTANT = """
				/**
				 * ${kind} entity, declared by {@link ${member}}.
				 */
				public static final String ${name} = "${id}";
		""";

	/**
	 * A placeholder without a value is an error, not a text left in the generated code.
	 */
	private static final boolean FAIL_ON_UNKNOWN_PLACEHOLDER = true;

	/**
	 * Values go to the code as they are. The substitutor does not look for placeholders in them,
	 * so the code of the constants cannot change in the class template.
	 */
	private static final boolean NO_PLACEHOLDERS_IN_VALUES = true;

	/**
	 * Not used, the class has static methods only.
	 */
	private MetamodelSource() {
		// Only templates live here, there is nothing to create.
	}

	/**
	 * Writes the source code of a device metamodel.
	 *
	 * @param packageName the package of the device, empty for the unnamed package
	 * @param className the simple name of the metamodel class, for example {@code BeczkochronMeta}
	 * @param device the javadoc reference to the device class, for example {@code Garden.Soil}
	 * @param source the qualified name of the device class, for example {@code com.example.Tank}
	 * @param entities the entity constants of the device
	 * @return The Java source code of the metamodel class
	 */
	static String of(
		final String packageName,
		final String className,
		final String device,
		final String source,
		final List<EntityConstant> entities) {

		final var packageLine = packageLine(packageName);
		final var processor = MetamodelProcessor.class.getName();
		// The template puts the first constant at the right indentation, so the tabs before it and
		// the line break after the last one must go.

		final var constants = entities
			.stream()
			.map(MetamodelSource::constant)
			.collect(joining("\n"))
			.trim();

		final var values = Map.of(
			"package", packageLine,
			"device", device,
			"source", source,
			"processor", processor,
			"class", className,
			"constants", constants);

		return fill(CLASS, values);
	}

	/**
	 * Writes the package declaration. A class in the unnamed package has none, so its file starts
	 * with an empty line.
	 *
	 * @param packageName the package of the device, empty for the unnamed package
	 * @return The package line, or an empty text
	 */
	private static String packageLine(final String packageName) {

		if (isEmpty(packageName)) {
			return "";
		}

		return "package %s;".formatted(packageName);
	}

	/**
	 * Writes one entity constant with its javadoc.
	 *
	 * @param entity the entity constant
	 * @return The source code of the constant
	 */
	private static String constant(final EntityConstant entity) {

		final var kind = entity.kind();
		final var member = entity.member();
		final var name = entity.name();
		final var id = entity.id();

		final var values = Map.of(
			"kind", kind,
			"member", member,
			"name", name,
			"id", id);

		return fill(CONSTANT, values);
	}

	/**
	 * Puts values in the place of named placeholders {@code ${name}}.
	 *
	 * @param template the template with placeholders
	 * @param values the placeholder names and their values
	 * @return The text with values
	 * @throws IllegalArgumentException when the template has a placeholder without a value
	 * @see StringSubstitutor
	 */
	private static String fill(final String template, final Map<String, String> values) {
		return new StringSubstitutor(values)
			.setEnableUndefinedVariableException(FAIL_ON_UNKNOWN_PLACEHOLDER)
			.setDisableSubstitutionInValues(NO_PLACEHOLDERS_IN_VALUES)
			.replace(template);
	}
}
