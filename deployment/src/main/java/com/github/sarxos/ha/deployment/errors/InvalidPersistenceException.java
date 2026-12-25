package com.github.sarxos.ha.deployment.errors;

import org.jboss.jandex.FieldInfo;

import com.github.sarxos.ha.api.Persistent;
import com.github.sarxos.ha.api.Reducer.When;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.Transient;


/**
 * A wrong declaration of whether a value survives a restart: {@link Transient} together with
 * {@link Persistent}, one of them on an entity that a human does not set, on an entity with
 * {@link When} or on a field that is not an entity, or the Java keyword {@code transient} on an
 * entity field.
 *
 * @author Bartosz Firyn (sarxos)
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

		return new InvalidPersistenceException("""
			Entity %s has both @Transient and @Persistent. Keep @Transient when the entity must \
			start from its initial value after a restart, or keep @Persistent (or nothing, it is \
			the default) when it must get back its value from before the restart.""".formatted(entity));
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

		return new InvalidPersistenceException("""
			Entity %s has @%s, but it is a sampling entity. The framework reads its source again \
			right after a restart, so its value never comes back from before the restart. \
			Remove @%s.""".formatted(
			entity,
			annotation,
			annotation));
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

		return new InvalidPersistenceException("""
			Entity %s has @%s, but it is a @%s, which a human does not set. Only a @Switch and \
			a @Numeric get back their value after a restart. The device sets the value of a \
			sensor again after the restart. Remove @%s.""".formatted(
			entity,
			annotation,
			kind,
			annotation));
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

		return new InvalidPersistenceException("""
			Entity %s has @%s, but it also has @When. Its value comes from the state of the \
			reducer, so the state type of the reducer decides what survives a restart. Remove \
			@%s from the entity, and put it on the state type instead.""".formatted(
			entity,
			annotation,
			annotation));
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

		return new InvalidPersistenceException("""
			Field %s has @%s, but it is not an entity, so the framework ignores the annotation. \
			Add @Switch or @Numeric, or remove @%s.""".formatted(
			fieldName,
			annotation,
			annotation));
	}

	/**
	 * Creates the exception for an entity field with the Java keyword {@code transient}.
	 *
	 * @param field the entity field
	 * @return The exception
	 */
	public static InvalidPersistenceException keyword(final FieldInfo field) {

		final var entity = describe(field);

		return new InvalidPersistenceException("""
			Entity %s has the Java keyword transient, which the framework does not read. Remove \
			the keyword, and add @Transient when the entity must start from its initial value \
			after a restart.""".formatted(entity));
	}
}
