package com.github.sarxos.ha.runtime;

import java.time.Instant;


/**
 * One parameter of a reducer method, as the extension found it at build time. The arguments are
 * plain data. The reducer evaluator decides with one {@code switch} where the value of each one
 * comes from.
 *
 * @author Bartosz Firyn (sarxos)
 */
public sealed interface ReducerArgument {

	/**
	 * The first parameter of the reducer method, which gets the current state.
	 */
	record Current() implements ReducerArgument {}

	/**
	 * A parameter with {@code @Entity}, which gets the value of an entity of the same device.
	 *
	 * @param entity the identifier of the entity
	 * @param required true for a primitive parameter, which cannot take {@code null}, so the
	 *            reducer waits for the first value of the entity
	 */
	record Input(String entity, boolean required) implements ReducerArgument {}

	/**
	 * A parameter of type {@link Instant} without annotations, which gets the time of the step.
	 */
	record Now() implements ReducerArgument {}
}
