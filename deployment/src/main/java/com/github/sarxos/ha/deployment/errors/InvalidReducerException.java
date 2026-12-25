package com.github.sarxos.ha.deployment.errors;

import static java.util.stream.Collectors.joining;
import static org.apache.commons.lang3.StringUtils.capitalize;

import java.util.Collection;
import java.util.List;

import org.jboss.jandex.DotName;
import org.jboss.jandex.MethodInfo;
import org.jboss.jandex.MethodParameterInfo;


/**
 * A reducer method with a wrong shape: a second reducer of the same device, a wrong modifier, a
 * blank name, a state type that is not sealed, a wrong initial state, a parameter the framework
 * cannot fill, or a parameter that reads an output of the reducer.
 *
 * @author Bartosz Firyn (sarxos)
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

		return new InvalidReducerException("""
			Device %s has %s reducers: %s. A device has at most one reducer. \
			Merge the logic into one reducer method and keep the effects in observers.""".formatted(
			deviceId,
			methods.size(),
			described));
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

		return new InvalidReducerException("""
			Reducer %s is %s, but the framework calls it on the device bean. \
			Remove the modifier %s.""".formatted(
			reducer,
			modifier,
			modifier));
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

		return new InvalidReducerException("""
			Reducer %s has @%s, but a reducer is not a sensor method. The framework runs the \
			reducer when one of its inputs changes, and on each tick when it takes an Instant. \
			Remove @%s.""".formatted(
			reducer,
			policy,
			policy));
	}

	/**
	 * Creates the exception for a reducer without a name.
	 *
	 * @param method the reducer method
	 * @return The exception
	 */
	public static InvalidReducerException blankName(final MethodInfo method) {

		final var reducer = describe(method);

		return new InvalidReducerException("""
			Reducer %s has a blank name. Set the name of the state in @Reducer(name = "...")."""
			.formatted(reducer));
	}

	/**
	 * Creates the exception for a reducer that does not return a sealed type.
	 *
	 * @param method the reducer method
	 * @return The exception
	 */
	public static InvalidReducerException notSealed(final MethodInfo method) {

		final var reducer = describe(method);
		final var returnType = describe(method.returnType().name());

		return new InvalidReducerException("""
			Reducer %s returns %s, which is not a sealed type. A reducer returns the next \
			state of a sealed type, for example sealed interface Heater permits Idle, Heating, \
			so the compiler checks that the reducer handles each state.""".formatted(
			reducer,
			returnType));
	}

	/**
	 * Creates the exception for a reducer whose first parameter is not the current state.
	 *
	 * @param method the reducer method
	 * @return The exception
	 */
	public static InvalidReducerException noCurrentState(final MethodInfo method) {

		final var reducer = describe(method);
		final var stateType = describe(method.returnType().name());
		final var methodName = method.name();

		return new InvalidReducerException("""
			The first parameter of reducer %s must be the current state of type %s. \
			Add it as the first parameter, for example %s(final %s current, ...).""".formatted(
			reducer,
			stateType,
			methodName,
			stateType));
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
		final var stateType = describe(method.returnType().name());
		final var permittedStates = describeClasses(permitted);

		return new InvalidReducerException("""
			Initial state %s of reducer %s is not a state of %s. Use one of: %s.""".formatted(
			initialState,
			reducer,
			stateType,
			permittedStates));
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

		return new InvalidReducerException("""
			State %s of reducer %s has no constructor without parameters and no constructor \
			with one Instant parameter, so the framework cannot create it. Add one of them, \
			for example record %s(Instant since).""".formatted(
			stateClass,
			reducer,
			stateClass));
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

		return new InvalidReducerException("""
			The framework cannot fill %s of type %s. Annotate it with @Entity to get the value \
			of an entity, or use the type Instant to get the time of the step.""".formatted(
			input,
			parameterType));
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

		return new InvalidReducerException("""
			%s reads entity '%s', which the reducer itself sets. A reducer must not read its \
			own outputs, because each step would trigger the next one. Read the state from \
			the first parameter instead.""".formatted(
			input,
			entityId));
	}
}
