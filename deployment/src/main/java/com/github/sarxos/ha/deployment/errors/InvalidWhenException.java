package com.github.sarxos.ha.deployment.errors;

import static com.github.sarxos.ha.deployment.utils.MessageUtils.substitute;

import java.util.Collection;
import java.util.Map;

import org.jboss.jandex.DotName;
import org.jboss.jandex.FieldInfo;


/**
 * A wrong {@code @When}: on a field that is not an entity, on an entity the reducer cannot set,
 * in a device without a reducer, with a class that is not a state of the reducer, or on a switch
 * whose state a command cannot ask for.
 *
 * @author Bartosz Firyn (sarxos)
 */
@SuppressWarnings("serial")
public final class InvalidWhenException extends ModelException {

	/**
	 * Creates the exception.
	 *
	 * @param message full sentences saying what is wrong, where, and what to change
	 */
	private InvalidWhenException(final String message) {
		super(message);
	}

	/**
	 * Creates the exception for {@code @When} on a field without an entity annotation.
	 *
	 * @param field the field
	 * @return The exception
	 */
	public static InvalidWhenException notEntity(final FieldInfo field) {

		final var fieldName = describe(field);
		final var values = Map.of("fieldName", fieldName);

		return new InvalidWhenException(substitute("""
			Field ${fieldName} has @When, but it is not an entity. Add @BinarySensor to show the \
			state of the reducer in Home Assistant, or remove @When.""", values));
	}

	/**
	 * Creates the exception for {@code @When} in a device without a reducer.
	 *
	 * @param field the entity field
	 * @param deviceId the device identifier
	 * @return The exception
	 */
	public static InvalidWhenException noReducer(final FieldInfo field, final String deviceId) {

		final var entity = describe(field);
		final var values = Map.of(
			"entity", entity,
			"deviceId", deviceId);

		return new InvalidWhenException(substitute("""
			Entity ${entity} has @When, but device ${deviceId} has no @Reducer method. Add a \
			reducer to the device, or remove @When.""", values));
	}

	/**
	 * Creates the exception for {@code @When} on an entity of a kind the reducer cannot set.
	 *
	 * @param field the entity field
	 * @param annotation the simple name of the entity annotation, for example {@code Numeric}
	 * @return The exception
	 */
	public static InvalidWhenException kind(final FieldInfo field, final String annotation) {

		final var entity = describe(field);
		final var values = Map.of(
			"entity", entity,
			"annotation", annotation);

		return new InvalidWhenException(substitute("""
			Entity ${entity} is a @${annotation}, but @When goes only on a @BinarySensor or a \
			@Switch, which is ON or OFF. Change the entity annotation, or remove @When.""", values));
	}

	/**
	 * Creates the exception for a switch whose state is the initial state of the reducer.
	 *
	 * @param field the entity field
	 * @param state the class from {@code @When}
	 * @return The exception
	 */
	public static InvalidWhenException initialSwitch(final FieldInfo field, final DotName state) {

		final var entity = describe(field);
		final var stateClass = describe(state);
		final var values = Map.of(
			"entity", entity,
			"stateClass", stateClass);

		return new InvalidWhenException(substitute("""
			Switch ${entity} has @When(${stateClass}.class), the initial state of the reducer. \
			The command OFF gives the initial state, so the switch could never be OFF. Use another \
			state in @When, or make the switch a @BinarySensor.""", values));
	}

	/**
	 * Creates the exception for a switch whose state the framework cannot create.
	 *
	 * @param field the entity field
	 * @param state the class from {@code @When}
	 * @return The exception
	 */
	public static InvalidWhenException notCreatable(final FieldInfo field, final DotName state) {

		final var entity = describe(field);
		final var stateClass = describe(state);
		final var values = Map.of(
			"entity", entity,
			"stateClass", stateClass);

		return new InvalidWhenException(substitute("""
			Switch ${entity} has @When(${stateClass}.class), but the framework cannot create \
			${stateClass} for the command ON. Use a record with a constructor without parameters \
			or with one Instant parameter, or make the switch a @BinarySensor.""", values));
	}

	/**
	 * Creates the exception for {@code @When} on a sampling entity.
	 *
	 * @param field the entity field
	 * @return The exception
	 */
	public static InvalidWhenException sampling(final FieldInfo field) {

		final var entity = describe(field);
		final var values = Map.of("entity", entity);

		return new InvalidWhenException(substitute("""
			Entity ${entity} has both @Sampling and @When. Its value would come from two places. \
			Remove one of them.""", values));
	}

	/**
	 * Creates the exception for a class that is not a state of the reducer.
	 *
	 * @param field the entity field
	 * @param state the class from {@code @When}
	 * @param stateType the sealed state type of the reducer
	 * @param permitted the concrete states of the reducer
	 * @return The exception
	 */
	public static InvalidWhenException notPermitted(
		final FieldInfo field,
		final DotName state,
		final DotName stateType,
		final Collection<DotName> permitted) {

		final var entity = describe(field);
		final var stateClass = describe(state);
		final var reducerType = describe(stateType);
		final var permittedStates = describeClasses(permitted);
		final var values = Map.of(
			"entity", entity,
			"stateClass", stateClass,
			"reducerType", reducerType,
			"permittedStates", permittedStates);

		return new InvalidWhenException(substitute("""
			Entity ${entity} has @When(${stateClass}.class), but ${stateClass} is not a state of \
			${reducerType}. Use one of: ${permittedStates}.""", values));
	}
}
