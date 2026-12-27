package com.github.sarxos.ha.runtime;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import com.github.sarxos.ha.runtime.ReducerArgument.Input;
import com.github.sarxos.ha.runtime.ReducerArgument.Now;


/**
 * How the framework calls a reducer method. The extension creates it at build time from the
 * signature of the method, so the runtime reads no annotations and no parameters. It is the
 * policy of the state of a reducer, as {@code every} is the policy of a sampling sensor.
 *
 * @param initial the class of the state before the first step
 * @param arguments the parameters of the method, in their order
 * @param states all states of the reducer, sorted by name
 */
public record Reduction(Class<?> initial, List<ReducerArgument> arguments, List<ReducerState> states) {

	/**
	 * Creates the reduction with copies of the lists.
	 *
	 * @param initial the class of the state before the first step
	 * @param arguments the parameters of the method, in their order
	 * @param states all states of the reducer, sorted by name
	 */
	public Reduction {
		arguments = List.copyOf(arguments);
		states = List.copyOf(states);
	}

	/**
	 * Returns the names of the states, the values that the entity of the state can have in Home
	 * Assistant.
	 *
	 * @return The names, in the order of the states
	 */
	public List<String> stateNames() {
		return states
			.stream()
			.map(ReducerState::name)
			.toList();
	}

	/**
	 * Finds a state by its name.
	 *
	 * @param name simple name of the record, for example {@code Tripped}
	 * @return The state, empty when the reducer has no state with this name
	 */
	public Optional<ReducerState> findState(final String name) {
		return states
			.stream()
			.filter(state -> Objects.equals(state.name(), name))
			.findFirst();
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
	 * Indicates whether the reducer takes the time, so it runs on each tick.
	 *
	 * @return True when the method has an {@link Instant} parameter
	 */
	public boolean isTimed() {
		return arguments
			.stream()
			.anyMatch(Now.class::isInstance);
	}
}
