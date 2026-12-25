package com.github.sarxos.ha.runtime;

import java.lang.reflect.InvocationTargetException;

import com.github.sarxos.ha.api.Changed;

import jakarta.enterprise.util.TypeLiteral;


/**
 * Event types of the changes of entities. CDI selects an event type with a generic argument only
 * through a {@link TypeLiteral}. A type literal is a subclass that names the type in its
 * signature, for example {@code TypeLiteral<Changed<Heater>>}. Such a subclass cannot be made at
 * runtime, so the extension generates one for each value type of an entity at build time, simple
 * types such as {@code Double} and the state types of reducers alike. This class gives the name of
 * the generated class and creates its instance.
 * <p>
 * Without the literal, an observer of {@code Changed<Heater>} would pass the build and never get
 * an event.
 *
 * @author Bartosz Firyn (sarxos)
 */
public final class ChangeTypes {

	/**
	 * The package of the generated literals. The value type can be in a package where the
	 * extension cannot add a class, for example {@code java.lang}, so all literals go here.
	 */
	private static final String PACKAGE = "com.github.sarxos.ha.generated";

	/**
	 * Comes before the escaped name of the value type in the name of a literal.
	 */
	private static final String PREFIX = "Changed_";

	private ChangeTypes() {
		// Names and one factory method, nothing to keep.
	}

	/**
	 * Returns the name of the literal class generated for a value type. The dots of the value type
	 * become single underscores, and its own underscores become double ones, so two value types
	 * never get the same literal.
	 *
	 * @param valueType the binary name of the value type, for example {@code java.lang.Double}
	 * @return The binary name of the literal, for example
	 *         {@code com.github.sarxos.ha.generated.Changed_java_lang_Double}
	 */
	public static String literalName(final String valueType) {

		final var escaped = valueType
			.replace("_", "__")
			.replace('.', '_');

		return PACKAGE + "." + PREFIX + escaped;
	}

	/**
	 * Creates the literal of {@code Changed<V>} for a value type.
	 *
	 * @param valueType the value type of an entity
	 * @param loader the class loader of the application, which has the generated literals
	 * @return The literal of the change event of the value type
	 * @throws IllegalStateException when the extension did not generate the literal
	 */
	@SuppressWarnings("unchecked")
	static TypeLiteral<? extends Changed<?>> literalOf(final Class<?> valueType, final ClassLoader loader) {

		final var name = literalName(valueType.getName());

		try {
			final var literal = Class.forName(name, true, loader);
			final var constructor = literal.getDeclaredConstructor();
			return (TypeLiteral<? extends Changed<?>>) constructor.newInstance();
		} catch (final ClassNotFoundException | NoSuchMethodException | InstantiationException | IllegalAccessException | InvocationTargetException e) {
			throw new IllegalStateException("""
				Event type %s of the entity values of type %s is missing. The extension generates \
				it at build time. Check that quarkus-home-assistant-deployment is on the build \
				path.""".formatted(name, valueType.getName()), e);
		}
	}
}
