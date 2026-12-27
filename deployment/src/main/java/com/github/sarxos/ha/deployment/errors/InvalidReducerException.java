package com.github.sarxos.ha.deployment.errors;

import static com.github.sarxos.ha.deployment.utils.AnnotationTargetUtils.getMethodReturnType;
import static com.github.sarxos.ha.deployment.utils.MessageUtils.substitute;
import static java.util.stream.Collectors.joining;
import static org.apache.commons.lang3.StringUtils.capitalize;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import org.jboss.jandex.DotName;
import org.jboss.jandex.MethodInfo;
import org.jboss.jandex.MethodParameterInfo;


/**
 * A reducer method with a wrong shape: a second reducer of the same device, a wrong modifier, a
 * blank name, a state type that is not sealed, a state that is not a record, two states with the
 * same name, a wrong initial state, a parameter the framework cannot fill, or a parameter that
 * reads an output of the reducer.
 */
@SuppressWarnings("serial")
public final class InvalidReducerException extends ModelException {

	/**
	 * Creates the exception.
	 *
	 * @param message full sentences saying what is wrong, where, and what to change
	 */
	private InvalidReducerException(final String message) {
		super(message);
	}

	/**
	 * Creates the exception for a device with more than one reducer.
	 *
	 * @param deviceId the device identifier
	 * @param methods the reducer methods of the device
	 * @return The exception
	 */
	public static InvalidReducerException tooMany(final String deviceId, final List<MethodInfo> methods) {

		final var described = methods
			.stream()
			.map(ModelException::describe)
			.collect(joining(", "));
		final var count = methods.size();
		final var values = Map.of(
			"deviceId", deviceId,
			"count", count,
			"described", described);

		return new InvalidReducerException(substitute("""
			Device ${deviceId} has ${count} reducers: ${described}. A device has at most one \
			reducer. Merge the logic into one reducer method and keep the effects in observers.\
			""", values));
	}

	/**
	 * Creates the exception for a reducer method with a modifier the framework cannot call.
	 *
	 * @param method the reducer method
	 * @param modifier the wrong modifier, {@code private} or {@code static}
	 * @return The exception
	 */
	public static InvalidReducerException modifier(final MethodInfo method, final String modifier) {

		final var reducer = describe(method);
		final var values = Map.of(
			"reducer", reducer,
			"modifier", modifier);

		return new InvalidReducerException(substitute("""
			Reducer ${reducer} is ${modifier}, but the framework calls it on the device bean. \
			Remove the modifier ${modifier}.""", values));
	}

	/**
	 * Creates the exception for a reducer with a policy of a sensor method. The framework runs a
	 * reducer after a change of its inputs and on each tick, so {@code @Sampling} or
	 * {@code @Computing} would make the framework call it as a sensor method too.
	 *
	 * @param method the reducer method
	 * @param policy the simple name of the policy annotation, for example {@code Sampling}
	 * @return The exception
	 */
	public static InvalidReducerException policy(final MethodInfo method, final String policy) {

		final var reducer = describe(method);
		final var values = Map.of(
			"reducer", reducer,
			"policy", policy);

		return new InvalidReducerException(substitute("""
			Reducer ${reducer} has @${policy}, but a reducer is not a sensor method. The framework \
			runs the reducer when one of its inputs changes, and on each tick when it takes an \
			Instant. Remove @${policy}.""", values));
	}

	/**
	 * Creates the exception for a reducer without a name.
	 *
	 * @param method the reducer method
	 * @return The exception
	 */
	public static InvalidReducerException blankName(final MethodInfo method) {

		final var reducer = describe(method);
		final var values = Map.of("reducer", reducer);

		return new InvalidReducerException(substitute("""
			Reducer ${reducer} has a blank name. Set the name of the state in \
			@Reducer(name = "...").""", values));
	}

	/**
	 * Creates the exception for a reducer that does not return a sealed type.
	 *
	 * @param method the reducer method
	 * @return The exception
	 */
	public static InvalidReducerException notSealed(final MethodInfo method) {

		final var reducer = describe(method);
		final var returnType = describe(getMethodReturnType(method));
		final var values = Map.of(
			"reducer", reducer,
			"returnType", returnType);

		return new InvalidReducerException(substitute("""
			Reducer ${reducer} returns ${returnType}, which is not a sealed type. A reducer returns \
			the next state of a sealed type, for example sealed interface Heater permits Idle, \
			Heating, so the compiler checks that the reducer handles each state.""", values));
	}

	/**
	 * Creates the exception for a reducer whose first parameter is not the current state.
	 *
	 * @param method the reducer method
	 * @return The exception
	 */
	public static InvalidReducerException noCurrentState(final MethodInfo method) {

		final var reducer = describe(method);
		final var stateType = describe(getMethodReturnType(method));
		final var methodName = method.name();
		final var values = Map.of(
			"reducer", reducer,
			"stateType", stateType,
			"methodName", methodName);

		return new InvalidReducerException(substitute("""
			The first parameter of reducer ${reducer} must be the current state of type \
			${stateType}. Add it as the first parameter, for example \
			${methodName}(final ${stateType} current, ...).""", values));
	}

	/**
	 * Creates the exception for an initial state that is not a state of the reducer.
	 *
	 * @param method the reducer method
	 * @param initial the class from {@code @Reducer(initial)}
	 * @param permitted the concrete states of the reducer
	 * @return The exception
	 */
	public static InvalidReducerException initialNotPermitted(
		final MethodInfo method,
		final DotName initial,
		final Collection<DotName> permitted) {

		final var initialState = describe(initial);
		final var reducer = describe(method);
		final var stateType = describe(getMethodReturnType(method));
		final var permittedStates = describeClasses(permitted);
		final var values = Map.of(
			"initialState", initialState,
			"reducer", reducer,
			"stateType", stateType,
			"permittedStates", permittedStates);

		return new InvalidReducerException(substitute("""
			Initial state ${initialState} of reducer ${reducer} is not a state of ${stateType}. \
			Use one of: ${permittedStates}.""", values));
	}

	/**
	 * Creates the exception for a state the framework cannot create.
	 *
	 * @param method the reducer method
	 * @param state the class of the state
	 * @return The exception
	 */
	public static InvalidReducerException notCreatable(final MethodInfo method, final DotName state) {

		final var stateClass = describe(state);
		final var reducer = describe(method);
		final var values = Map.of(
			"stateClass", stateClass,
			"reducer", reducer);

		return new InvalidReducerException(substitute("""
			State ${stateClass} of reducer ${reducer} has no constructor without parameters and \
			no constructor with one Instant parameter, so the framework cannot create it. Add one \
			of them, for example record ${stateClass}(Instant since).""", values));
	}

	/**
	 * Creates the exception for a state that is not a record.
	 *
	 * @param method the reducer method
	 * @param state the class of the state
	 * @return The exception
	 */
	public static InvalidReducerException notRecord(final MethodInfo method, final DotName state) {

		final var stateClass = describe(state);
		final var reducer = describe(method);
		final var values = Map.of(
			"stateClass", stateClass,
			"reducer", reducer);

		return new InvalidReducerException(substitute("""
			State ${stateClass} of reducer ${reducer} is not a record. The state is visible in \
			Home Assistant with its data and comes back after a restart, so the framework must \
			know the data. Change ${stateClass} to a record.""", values));
	}

	/**
	 * Creates the exception for states with the same simple name.
	 *
	 * @param method the reducer method
	 * @param name the simple name
	 * @param states the classes of the states with this name
	 * @return The exception
	 */
	public static InvalidReducerException sameName(
		final MethodInfo method,
		final String name,
		final Collection<DotName> states) {

		final var reducer = describe(method);
		final var stateClasses = describeClasses(states);
		final var values = Map.of(
			"reducer", reducer,
			"name", name,
			"stateClasses", stateClasses);

		return new InvalidReducerException(substitute("""
			Reducer ${reducer} has more than one state with the name ${name}: ${stateClasses}. \
			The name is the value of the state in Home Assistant, and the framework finds the \
			state by it after a restart. Give each state its own name.""", values));
	}

	/**
	 * Creates the exception for a parameter that is neither an entity nor the time.
	 *
	 * @param parameter the parameter of the reducer method
	 * @return The exception
	 */
	public static InvalidReducerException unannotated(final MethodParameterInfo parameter) {

		final var input = describeParameter(parameter);
		final var parameterType = describe(parameter.type());
		final var values = Map.of(
			"input", input,
			"parameterType", parameterType);

		return new InvalidReducerException(substitute("""
			The framework cannot fill ${input} of type ${parameterType}. Annotate it with @Entity \
			to get the value of an entity, or use the type Instant to get the time of the step.\
			""", values));
	}

	/**
	 * Creates the exception for a parameter that reads an output of the reducer: its state or
	 * an entity with {@code @When}.
	 *
	 * @param parameter the parameter of the reducer method
	 * @param entityId the identifier in {@code @Entity}
	 * @return The exception
	 */
	public static InvalidReducerException ownOutput(final MethodParameterInfo parameter, final String entityId) {

		final var input = capitalize(describeParameter(parameter));
		final var values = Map.of(
			"input", input,
			"entityId", entityId);

		return new InvalidReducerException(substitute("""
			${input} reads entity '${entityId}', which the reducer itself sets. A reducer must not \
			read its own outputs, because each step would trigger the next one. Read the state \
			from the first parameter instead.""", values));
	}
}
