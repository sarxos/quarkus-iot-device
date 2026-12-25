package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.HaDotNames.ENTITY;

import java.util.List;

import org.jboss.jandex.DotName;
import org.jboss.jandex.IndexView;
import org.jboss.jandex.MethodParameterInfo;

import com.github.sarxos.ha.deployment.utils.TypeUtils;
import com.github.sarxos.ha.runtime.ReducerArgument;
import com.github.sarxos.ha.runtime.ReducerArgument.Current;
import com.github.sarxos.ha.runtime.ReducerArgument.Input;
import com.github.sarxos.ha.runtime.ReducerArgument.Now;
import com.github.sarxos.ha.runtime.Reduction;


/**
 * Creates the reductions of reducer methods at build time. The signature of the method becomes a
 * list of arguments, so the runtime reads no annotations and no parameters.
 * <p>
 * It runs before the validation steps, like {@link EntityDescriptors}, so it must not fail on an
 * invalid reducer. The validation steps report the problem.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class Reductions {

	private Reductions() {
		// Static conversions only, nothing to keep.
	}

	/**
	 * Describes how the framework calls a reducer method.
	 *
	 * @param reducer the state of a reducer, declared by a method with {@code @Reducer}
	 * @return The initial state and the arguments of the method
	 */
	static Reduction of(final EntityBuildItem reducer) {

		final var view = new ReducerBuildItem(reducer);
		final var arguments = view
			.method()
			.parameters()
			.stream()
			.map(Reductions::argument)
			.toList();

		return new Reduction(EntityDescriptors.load(view.initial()), arguments);
	}

	/**
	 * Returns the classes the runtime creates with reflection: the concrete states of each state
	 * type.
	 *
	 * @param index the index of the application
	 * @param reducers the valid reducers
	 * @return Binary names of the classes, each once
	 */
	static String[] reflectiveClasses(final IndexView index, final List<ReducerBuildItem> reducers) {
		return reducers
			.stream()
			.map(ReducerBuildItem::stateType)
			.distinct()
			.map(stateType -> ReducerRules.concreteStates(index, stateType))
			.flatMap(states -> states
				.stream()
				.map(DotName::toString))
			.toArray(String[]::new);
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

		final var required = TypeUtils.isPrimitive(parameter);

		return new Input(entity, required);
	}
}
