package com.github.sarxos.ha.runtime;

import static java.util.stream.Collectors.toCollection;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import com.github.sarxos.ha.runtime.ReadTracker.Tracked;
import com.github.sarxos.ha.runtime.ReadTracker.Tracked.Failure;
import com.github.sarxos.ha.runtime.ReadTracker.Tracked.Success;


/**
 * Dependencies of computed sensors on the entities they read. When an entity changes, the computed
 * sensors that read it become dirty. The registry recomputes the dirty sensors at the end of the
 * outermost transaction, so each sensor is computed once, also when many entities change.
 * <p>
 * Dependencies are dynamic. Each computation records again what it reads, so a sensor with an
 * {@code if} depends only on the branch that ran the last time.
 * <p>
 * WARNING! NOT THREAD-SAFE! Must be used under {@link DeviceRegistry} lock!
 */
final class DependencyGraph {

	/**
	 * Evaluations of the computed sensors, by sensor.
	 */
	private final Map<EntityState<?>, Evaluation> evaluations = new LinkedHashMap<>();

	/**
	 * Entities read by each computed sensor in its last computation, by sensor. Entity that is a
	 * key of this map depends on a set of entities stored as value. A sensor that reads an entity
	 * becomes dependent on it.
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
	 * Checks whether a node can be computed now. A node of a device that has not read its sensors
	 * yet cannot, because its inputs have no values. It stays dirty until it can.
	 */
	private final Predicate<EntityState<?>> isReady;

	/**
	 * Creates an empty graph.
	 *
	 * @param isReady checks whether a node can be computed now
	 */
	DependencyGraph(final Predicate<EntityState<?>> isReady) {
		this.isReady = isReady;
	}

	/**
	 * Adds a computed sensor. It is dirty until its first computation, because it has no value yet.
	 *
	 * @param sensor the state of the computed sensor
	 * @param evaluation computes the sensor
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
	 * Marks a node dirty without a change of its inputs. Time is not an entity, so nothing marks
	 * a node that takes the time when the time moves. The tick does it instead: it touches such
	 * nodes, and they are computed once at the end of the tick transaction (a tick in the graph).
	 * A state that is not a node is ignored.
	 *
	 * @param node the state of a node in the graph
	 */
	void touch(final EntityState<?> node) {

		final var isNode = evaluations.containsKey(node);

		if (isNode) {
			dirty.add(node);
		}
	}

	/**
	 * Checks whether no computed sensor waits to be computed again. Sensors that are not ready do
	 * not count, because nothing can compute them now.
	 *
	 * @param filter selects the sensors to check
	 * @return True when none of these sensors is ready and dirty
	 */
	boolean isSettled(final Predicate<EntityState<?>> filter) {
		return dirty
			.stream()
			.filter(filter)
			.noneMatch(isReady);
	}

	/**
	 * Counts the sensors that wait to be computed again and can be computed now.
	 *
	 * @return Number of sensors that are ready and dirty
	 */
	long countDirty() {
		return dirty
			.stream()
			.filter(isReady)
			.count();
	}

	/**
	 * Removes ready sensors from the dirty set. Used when the registry stops the computation,
	 * so the next transaction does not continue it, and at the beginning of each computation.
	 *
	 * @param filter selects the sensors to remove
	 * @return The sensors that were dirty and ready, in the order they became dirty
	 */
	Set<EntityState<?>> takeDirty(final Predicate<EntityState<?>> filter) {

		final var sensors = dirty
			.stream()
			.filter(filter)
			.filter(isReady)
			.collect(toCollection(LinkedHashSet<EntityState<?>>::new));

		dirty.removeAll(sensors);

		return sensors;
	}

	/**
	 * Computes again the dirty sensors that are ready, each once. A sensor that reads another dirty
	 * sensor is computed after it, so it never mixes a new input with an old value of the other sensor (a
	 * glitch). The order comes from the dependencies of the last computation. A sensor that
	 * becomes dirty after its computation in this round, for example through a synchronous
	 * observer, waits for the next round. When an observer throws, the sensors that were not
	 * computed yet stay dirty.
	 * <p>
	 * The filter can leave out a sensor that another one reads, for example a sensor of a different
	 * device. It stays dirty, and when it changes later, the sensors that read it are computed again.
	 *
	 * @param filter selects the sensors to compute
	 */
	void recompute(final Predicate<EntityState<?>> filter) {

		final var pending = takeDirty(filter);

		try {
			while (!pending.isEmpty()) {

				final var sensor = pending
					.iterator()
					.next();

				recomputeAfterDependencies(sensor, pending);
			}
		} finally {
			dirty.addAll(pending);
		}
	}

	/**
	 * Computes at once the dirty nodes that read only the given node, for example the entities
	 * with {@code @When} of a reducer state. Such a node cannot mix a new input with an old value
	 * (a glitch), because its only input already has its final value. The other dirty nodes wait
	 * for the end of the outermost transaction, as usual.
	 *
	 * @param node the node that changed
	 */
	void recomputeSoleReaders(final EntityState<?> node) {

		final var only = Set.<EntityState<?>> of(node);
		final var readers = dirty
			.stream()
			.filter(reader -> only.equals(dependencies.get(reader)))
			.toList();

		for (final var reader : readers) {
			dirty.remove(reader);
			recompute(reader);
		}
	}

	/**
	 * Computes the dirty sensors the sensor read the last time, and then the sensor. A sensor is
	 * removed from the pending set before its dependencies, so a cycle of sensors ends.
	 *
	 * @param sensor the computed sensor
	 * @param pending the sensors of this round not computed yet
	 */
	private void recomputeAfterDependencies(
		final EntityState<?> sensor,
		final Set<EntityState<?>> pending) {

		final var isPending = pending.remove(sensor);

		if (!isPending) {
			return;
		}

		final var reads = dependencies.getOrDefault(sensor, Set.of());

		for (final var read : reads) {
			recomputeAfterDependencies(read, pending);
		}

		// A dependency computed just now marked the sensor dirty again. This computation reads the
		// new value, so the mark is not needed.

		dirty.remove(sensor);
		recompute(sensor);
	}

	/**
	 * Computes one sensor, replaces its dependencies with what the computation read, and then sets
	 * the new value. A failed computation can stop before it reads all entities it needs. Thus its
	 * dependencies are the old ones and the entities read before the failure. A change of any of
	 * them computes the sensor again, so the sensor can get a correct value again. A failed
	 * computation keeps the last value.
	 *
	 * @param sensor the computed sensor
	 */
	private void recompute(final EntityState<?> sensor) {

		final var evaluation = evaluations.get(sensor);
		final var tracked = evaluation.evaluate();
		final var reads = switch (tracked) {
			case Success<?> success -> success.reads();
			case Failure<?> failure -> withOldDependencies(sensor, failure.reads());
		};

		// The dependencies must be linked before the value is set. Synchronous observers of the
		// new value can change an entity that the sensor reads. Only a linked dependency makes
		// the sensor dirty again, so it is computed again in the next round.

		link(sensor, reads);

		if (tracked instanceof Success<?> success) {
			sensor.updateComputed(success.value());
		}
	}

	/**
	 * Adds the current dependencies of the sensor to the entities read.
	 *
	 * @param sensor the computed sensor
	 * @param reads the entities read in the last computation
	 * @return Unmodifiable set of the old dependencies and the entities read
	 */
	private Set<EntityState<?>> withOldDependencies(
		final EntityState<?> sensor,
		final Set<EntityState<?>> reads) {

		final var old = dependencies.getOrDefault(sensor, Set.of());
		final var all = new LinkedHashSet<EntityState<?>>(old);

		all.addAll(reads);

		return Set.copyOf(all);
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
	 * Removes the sensor from the dependents of the entity. An entity without dependents is removed
	 * from the map, so the map does not keep entities no sensor reads.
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
	 * Returns the computed sensors that read the entity. Creates an empty set on the first call for
	 * the entity, so the caller can add a sensor to it.
	 *
	 * @param state the entity
	 * @return Modifiable set of the sensors that read the entity
	 */
	private Set<EntityState<?>> dependentsOf(final EntityState<?> state) {
		return dependents.computeIfAbsent(state, _ -> new LinkedHashSet<>());
	}

	/**
	 * Computes one sensor.
	 */
	@FunctionalInterface
	interface Evaluation {

		/**
		 * Computes the sensor. Does not set its value, the graph does it after it links the
		 * dependencies.
		 *
		 * @return The value or the exception of the computation, with the entities it read
		 */
		Tracked<?> evaluate();
	}
}
