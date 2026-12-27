package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.HaDotNames.ENTITY;
import static com.github.sarxos.ha.deployment.HaDotNames.TRANSIENT;
import static com.github.sarxos.ha.deployment.utils.TypeUtils.isPrimitive;

import org.jboss.jandex.ClassInfo;
import org.jboss.jandex.MethodParameterInfo;

import com.github.sarxos.ha.api.Transient;
import com.github.sarxos.ha.runtime.ReducerArgument;
import com.github.sarxos.ha.runtime.ReducerArgument.Current;
import com.github.sarxos.ha.runtime.ReducerArgument.Input;
import com.github.sarxos.ha.runtime.ReducerArgument.Now;
import com.github.sarxos.ha.runtime.ReducerState;
import com.github.sarxos.ha.runtime.Reduction;


/**
 * Creates the reductions of reducer methods at build time. The signature of the method becomes a
 * list of arguments, so the runtime reads no annotations and no parameters.
 * <p>
 * It runs before the validation steps, like {@link EntityDescriptors}, so it must not fail on an
 * invalid reducer. The validation steps report the problem.
 */
final class Reductions {

	private Reductions() {
		// Static conversions only, nothing to keep.
	}

	/**
	 * Describes how the framework calls a reducer method.
	 *
	 * @param reducer the state of a reducer, declared by a method with {@code @Reducer}
	 * @return The initial state, the arguments of the method and all states
	 */
	static Reduction of(final EntityBuildItem reducer) {

		final var view = new ReducerBuildItem(reducer);
		final var arguments = view
			.method()
			.parameters()
			.stream()
			.map(Reductions::argument)
			.toList();

		final var initial = EntityDescriptors.load(view.initial());
		final var states = view
			.states()
			.stream()
			.map(Reductions::state)
			.toList();

		return new Reduction(initial, arguments, states);
	}

	/**
	 * Describes one state of a reducer.
	 *
	 * @param type the record of the state
	 * @return The state with its name in Home Assistant
	 */
	private static ReducerState state(final ClassInfo type) {

		final var name = type.simpleName();
		final var stateClass = EntityDescriptors.load(type.name());
		final var isPersistent = isPersistentState(type);

		return new ReducerState(name, stateClass, isPersistent);
	}

	/**
	 * Checks whether a state comes back after a restart. It does by default.
	 *
	 * @param state the record of the state
	 * @return True for a state without {@link Transient}
	 */
	static boolean isPersistentState(final ClassInfo state) {

		final var isTransient = state.hasDeclaredAnnotation(TRANSIENT);

		return !isTransient;
	}

	/**
	 * Converts one parameter to an argument. The first parameter is the current state, a
	 * parameter with {@code @Entity} is an input, and the rules allow only the time besides them.
	 *
	 * @param parameter the parameter of the reducer method
	 * @return The argument
	 */
	private static ReducerArgument argument(final MethodParameterInfo parameter) {

		if (parameter.position() == 0) {
			return new Current();
		}

		final var annotation = parameter.declaredAnnotation(ENTITY);

		if (annotation == null) {
			return new Now();
		}

		final var entity = annotation
			.value()
			.asString();

		// A primitive parameter cannot take null, so the reducer waits for the first value.

		final var required = isPrimitive(parameter);

		return new Input(entity, required);
	}
}
