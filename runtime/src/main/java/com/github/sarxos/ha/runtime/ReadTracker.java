package com.github.sarxos.ha.runtime;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.Callable;


/**
 * Records which entities a computation reads. The tracker is bound to a {@link ScopedValue} for
 * the time of the computation, and {@link EntityState#get()} records each read in it. Outside a
 * computation nothing is bound, and a read records nothing.
 * <p>
 * A scoped value is bound to one call on one thread, so two computations on two threads never
 * see the reads of each other.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class ReadTracker {

	/**
	 * Result of a tracked computation.
	 *
	 * @param <T> type of the result
	 * @param value the result
	 * @param reads the entities the computation read
	 */
	record Tracked<T>(T value, Set<EntityState<?>> reads) {}

	/**
	 * The tracker of the computation that runs now on this thread, if any.
	 */
	private static final ScopedValue<ReadTracker> CURRENT = ScopedValue.newInstance();

	/**
	 * Entities read by the computation. Only the thread of the computation writes to it.
	 */
	private final Set<EntityState<?>> reads = new LinkedHashSet<>();

	private ReadTracker() {
		// Created only by track().
	}

	/**
	 * Records a read of the entity, when a computation runs now on this thread.
	 *
	 * @param state the entity that was read
	 */
	static void record(final EntityState<?> state) {

		// The value is bound only inside track(), on the thread that runs the computation. Not
		// bound means that no computation runs now, for example a device or Home Assistant reads
		// the entity, so there is nothing to record.

		if (!CURRENT.isBound()) {
			return;
		}

		final var tracker = CURRENT.get();

		tracker.addRead(state);
	}

	/**
	 * Tells whether a computation runs now on this thread.
	 *
	 * @return True inside {@link #track(Callable)}, false outside
	 */
	static boolean isTracking() {
		return CURRENT.isBound();
	}

	/**
	 * Runs the computation and records the entities it reads.
	 *
	 * @param <T> type of the result
	 * @param computation the computation to run
	 * @return The result of the computation with the entities it read
	 * @throws Exception when the computation fails
	 */
	static <T> Tracked<T> track(final Callable<T> computation) throws Exception {

		final var tracker = new ReadTracker();
		final T value = ScopedValue
			.where(CURRENT, tracker)
			.call(computation::call);

		return tracker.result(value);
	}

	/**
	 * Adds the entity to the reads of the computation. An entity read many times is added once.
	 *
	 * @param state the entity that was read
	 */
	private void addRead(final EntityState<?> state) {
		reads.add(state);
	}

	/**
	 * Makes the result of the computation from its value and the entities it read. The value is a
	 * parameter, so this method cannot be called before the computation ends. Thus the reads are
	 * always complete, and nobody can take them too early by mistake.
	 *
	 * @param <T> type of the result
	 * @param value the value of the computation
	 * @return The value with an unmodifiable copy of the entities read
	 */
	private <T> Tracked<T> result(final T value) {

		final var copy = Set.copyOf(reads);
		final var tracked = new Tracked<>(value, copy);

		return tracked;
	}
}
