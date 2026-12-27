package com.github.sarxos.ha.deployment.errors;

import static com.github.sarxos.ha.deployment.utils.MessageUtils.substitute;

import java.util.Map;

import org.jboss.jandex.DotName;
import org.jboss.jandex.FieldInfo;

import com.github.sarxos.ha.api.Persistent;
import com.github.sarxos.ha.api.Reducer.When;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.Transient;


/**
 * A wrong declaration of whether a value survives a restart: {@link Transient} together with
 * {@link Persistent}, one of them on an entity that a human does not set, on an entity with
 * {@link When}, on a field that is not an entity or on a type that is not a state of a reducer, or
 * the Java keyword {@code transient} on an entity field.
 */
@SuppressWarnings("serial")
public final class InvalidPersistenceException extends ModelException {

	/**
	 * Creates the exception.
	 *
	 * @param message full sentences saying what is wrong, where, and what to change
	 */
	private InvalidPersistenceException(final String message) {
		super(message);
	}

	/**
	 * Creates the exception for a field with both {@link Transient} and {@link Persistent}.
	 *
	 * @param field the field
	 * @return The exception
	 */
	public static InvalidPersistenceException both(final FieldInfo field) {

		final var entity = describe(field);
		final var values = Map.of("entity", entity);

		return new InvalidPersistenceException(substitute("""
			Entity ${entity} has both @Transient and @Persistent. Keep @Transient when the entity \
			must start from its initial value after a restart, or keep @Persistent (or nothing, it \
			is the default) when it must get back its value from before the restart.""", values));
	}

	/**
	 * Creates the exception for a state of a reducer with both {@link Transient} and
	 * {@link Persistent}.
	 *
	 * @param type the record of the state
	 * @return The exception
	 */
	public static InvalidPersistenceException bothOnState(final DotName type) {

		final var state = describe(type);
		final var values = Map.of("state", state);

		return new InvalidPersistenceException(substitute("""
			State ${state} has both @Transient and @Persistent. Keep @Transient when the reducer \
			must start from its initial state after a restart, or keep @Persistent (or nothing, \
			it is the default) when it must come back to this state.""", values));
	}

	/**
	 * Creates the exception for {@link Transient} or {@link Persistent} on a type that is not a
	 * state of a reducer.
	 *
	 * @param type the annotated type
	 * @param annotation the simple name of the annotation, for example {@link Transient}
	 * @return The exception
	 */
	public static InvalidPersistenceException notState(final DotName type, final String annotation) {

		final var typeName = describe(type);
		final var values = Map.of(
			"typeName", typeName,
			"annotation", annotation);

		return new InvalidPersistenceException(substitute("""
			Type ${typeName} has @${annotation}, but it is not a state of a reducer, so the \
			framework ignores the annotation. Put it on a record that is one of the states, or \
			remove @${annotation}.""", values));
	}

	/**
	 * Creates the exception for {@link Transient} or {@link Persistent} on a sampling entity.
	 *
	 * @param field the entity field
	 * @param annotation the simple name of the annotation, for example {@link Transient}
	 * @return The exception
	 */
	public static InvalidPersistenceException sampling(final FieldInfo field, final String annotation) {

		final var entity = describe(field);
		final var values = Map.of(
			"entity", entity,
			"annotation", annotation);

		return new InvalidPersistenceException(substitute("""
			Entity ${entity} has @${annotation}, but it is a sampling entity. The framework reads \
			its source again right after a restart, so its value never comes back from before the \
			restart. Remove @${annotation}.""", values));
	}

	/**
	 * Creates the exception for {@link Transient} or {@link Persistent} on a read-only entity
	 * field that the device sets.
	 *
	 * @param field the entity field
	 * @param annotation the simple name of the annotation, for example {@link Persistent}
	 * @param kind the simple name of the entity annotation, for example {@link Sensor}
	 * @return The exception
	 */
	public static InvalidPersistenceException readOnly(
		final FieldInfo field,
		final String annotation,
		final String kind) {

		final var entity = describe(field);
		final var values = Map.of(
			"entity", entity,
			"annotation", annotation,
			"kind", kind);

		return new InvalidPersistenceException(substitute("""
			Entity ${entity} has @${annotation}, but it is a @${kind}, which a human does not set. \
			Only a @Switch and a @Numeric get back their value after a restart. The device sets \
			the value of a sensor again after the restart. Remove @${annotation}.""", values));
	}

	/**
	 * Creates the exception for {@link Transient} or {@link Persistent} on an entity with
	 * {@link When}.
	 *
	 * @param field the entity field
	 * @param annotation the simple name of the annotation, for example {@link Transient}
	 * @return The exception
	 */
	public static InvalidPersistenceException when(final FieldInfo field, final String annotation) {

		final var entity = describe(field);
		final var values = Map.of(
			"entity", entity,
			"annotation", annotation);

		return new InvalidPersistenceException(substitute("""
			Entity ${entity} has @${annotation}, but it also has @When. Its value comes from the \
			state of the reducer, so the state type of the reducer decides what survives a \
			restart. Remove @${annotation} from the entity, and put it on the record of the state \
			instead.\
			""", values));
	}

	/**
	 * Creates the exception for {@link Transient} or {@link Persistent} on a field without an
	 * entity annotation.
	 *
	 * @param field the field
	 * @param annotation the simple name of the annotation, for example {@link Transient}
	 * @return The exception
	 */
	public static InvalidPersistenceException notEntity(final FieldInfo field, final String annotation) {

		final var fieldName = describe(field);
		final var values = Map.of(
			"fieldName", fieldName,
			"annotation", annotation);

		return new InvalidPersistenceException(substitute("""
			Field ${fieldName} has @${annotation}, but it is not an entity, so the framework \
			ignores the annotation. Add @Switch or @Numeric, or remove @${annotation}.""", values));
	}

	/**
	 * Creates the exception for an entity field with the Java keyword {@code transient}.
	 *
	 * @param field the entity field
	 * @return The exception
	 */
	public static InvalidPersistenceException keyword(final FieldInfo field) {

		final var entity = describe(field);
		final var values = Map.of("entity", entity);

		return new InvalidPersistenceException(substitute("""
			Entity ${entity} has the Java keyword transient, which the framework does not read. \
			Remove the keyword, and add @Transient when the entity must start from its initial \
			value after a restart.""", values));
	}
}
