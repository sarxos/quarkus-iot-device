package com.github.sarxos.ha.runtime;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;


/**
 * Dependencies of computed sensors on the entities they read. When an entity changes, the computed
 * sensors that read it become dirty. The registry recomputes the dirty sensors at the end of the
 * outermost transaction, so each sensor is computed once, also when many entities change.
 * <p>
 * Dependencies are dynamic. Each computation records again what it reads, so a sensor with an
 * {@code if} depends only on the branch that ran the last time.
 * <p>
 * WARNING! NOT THREAD-SAFE! The registry uses it only under its lock.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class DependencyGraph {

	/**
	 * Evaluations of the computed sensors, by sensor.
	 */
	private final Map<EntityState<?>, Evaluation> evaluations = new LinkedHashMap<>();

	/**
	 * Entities read by each computed sensor in its last computation, by sensor.
	 */
	private final Map<EntityState<?>, Set<EntityState<?>>> dependencies = new HashMap<>();

	/**
	 * Computed sensors that read each entity, by entity. The reverse of {@link #dependencies}.
	 */
	private final Map<EntityState<?>, Set<EntityState<?>>> dependents = new HashMap<>();

	/**
	 * Computed sensors to compute again, in the order they became dirty.
	 */
	private final Set<EntityState<?>> dirty = new LinkedHashSet<>();

	/**
	 * Adds a computed sensor. It is dirty until its first computation, because it has no value
	 * yet.
	 *
	 * @param sensor the state of the computed sensor
	 * @param evaluation computes the sensor and sets its value
	 */
	void add(final EntityState<?> sensor, final Evaluation evaluation) {
		evaluations.put(sensor, evaluation);
		dirty.add(sensor);
	}

	/**
	 * Marks dirty the computed sensors that read the entity.
	 *
	 * @param state the entity whose value changed
	 */
	void changed(final EntityState<?> state) {

		final var sensors = dependents.getOrDefault(state, Set.of());

		dirty.addAll(sensors);
	}

	/**
	 * Tells whether no computed sensor waits to be computed again.
	 *
	 * @return True when nothing is dirty
	 */
	boolean isSettled() {
		return dirty.isEmpty();
	}

	/**
	 * Computes again all dirty sensors, each once. A sensor that becomes dirty during this round,
	 * for example through a synchronous observer, waits for the next round.
	 */
	void recompute() {

		final var round = List.copyOf(dirty);

		dirty.clear();
		round.forEach(this::recompute);
	}

	/**
	 * Computes one sensor and replaces its dependencies with what the computation read.
	 *
	 * @param sensor the computed sensor
	 */
	private void recompute(final EntityState<?> sensor) {

		final var evaluation = evaluations.get(sensor);
		final var reads = evaluation.evaluate();

		// A failed computation reads nothing reliable, so the old dependencies stay.

		reads.ifPresent(r -> link(sensor, r));
	}

	/**
	 * Replaces the dependencies of a sensor with the entities its last computation read.
	 *
	 * @param sensor the computed sensor
	 * @param reads the entities the sensor read in its last computation
	 */
	private void link(final EntityState<?> sensor, final Set<EntityState<?>> reads) {

		final var old = dependencies.getOrDefault(sensor, Set.of());

		old.forEach(state -> unlink(state, sensor));
		reads.forEach(state -> dependentsOf(state).add(sensor));

		dependencies.put(sensor, reads);
	}

	/**
	 * Removes the sensor from the dependents of the entity. An entity without dependents is
	 * removed from the map, so the map does not keep entities no sensor reads.
	 *
	 * @param state the entity the sensor read before
	 * @param sensor the computed sensor
	 */
	private void unlink(final EntityState<?> state, final EntityState<?> sensor) {

		final var sensors = dependents.get(state);

		sensors.remove(sensor);

		if (sensors.isEmpty()) {
			dependents.remove(state);
		}
	}

	/**
	 * Returns the computed sensors that read the entity. Creates an empty set on the first call
	 * for the entity, so the caller can add a sensor to it.
	 *
	 * @param state the entity
	 * @return Modifiable set of the sensors that read the entity
	 */
	private Set<EntityState<?>> dependentsOf(final EntityState<?> state) {
		return dependents.computeIfAbsent(state, s -> new LinkedHashSet<>());
	}

	/**
	 * Computes one sensor and sets its value.
	 */
	@FunctionalInterface
	interface Evaluation {

		/**
		 * Computes the sensor and sets its value.
		 *
		 * @return The entities the computation read, empty when the computation failed
		 */
		Optional<Set<EntityState<?>>> evaluate();
	}
}
