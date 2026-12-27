package com.github.sarxos.ha.runtime;

import com.github.sarxos.ha.api.Transient;


/**
 * One of the states a reducer can be in. The extension finds them at build time from the sealed
 * type of the state, so the runtime reads no annotations and no permitted subtypes.
 *
 * @param name simple name of the record, for example {@code Tripped}, visible in Home Assistant
 * @param type the record of the state
 * @param persistent true when the state survives a restart, false for a state with
 *            {@link Transient}
 */
public record ReducerState(String name, Class<?> type, boolean persistent) {}
