package com.github.sarxos.ha.runtime;

import java.time.Instant;
import java.util.List;

import com.github.sarxos.ha.runtime.ReducerArgument.Input;
import com.github.sarxos.ha.runtime.ReducerArgument.Now;


/**
 * How the framework calls a reducer method. The extension creates it at build time from the
 * signature of the method, so the runtime reads no annotations and no parameters. It is the
 * policy of the state of a reducer, as {@code every} is the policy of a sampling sensor.
 *
 * @author Bartosz Firyn (sarxos)
 * @param initial the class of the state before the first step
 * @param arguments the parameters of the method, in their order
 */
public record Reduction(Class<?> initial, List<ReducerArgument> arguments) {

	/**
	 * Creates the reduction with a copy of the arguments.
	 *
	 * @param initial the class of the state before the first step
	 * @param arguments the parameters of the method, in their order
	 */
	public Reduction {
		arguments = List.copyOf(arguments);
	}

	/**
	 * Returns the entities the reducer takes.
	 *
	 * @return The identifiers from the {@code @Entity} parameters, in the order of the parameters
	 */
	public List<String> inputs() {
		return arguments
			.stream()
			.filter(Input.class::isInstance)
			.map(Input.class::cast)
			.map(Input::entity)
			.toList();
	}

	/**
	 * Tells whether the reducer takes the time, so it runs on each tick.
	 *
	 * @return True when the method has an {@link Instant} parameter
	 */
	public boolean isTimed() {
		return arguments
			.stream()
			.anyMatch(Now.class::isInstance);
	}
}
