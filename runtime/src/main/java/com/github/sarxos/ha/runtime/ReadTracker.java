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
	 * Result of a tracked computation. A failed computation also has reads - the entities it read
	 * before the failure.
	 *
	 * @param <T> type of the result
	 */
	sealed interface Tracked<T> {

		/**
		 * Returns the entities the computation read.
		 *
		 * @return Unmodifiable set of the entities read, each one time
		 */
		Set<EntityState<?>> reads();

		/**
		 * A computation that ended with a value.
		 *
		 * @param <T> type of the result
		 * @param value the result
		 * @param reads the entities the computation read
		 */
		record Success<T>(T value, Set<EntityState<?>> reads) implements Tracked<T> {}

		/**
		 * A computation that ended with an exception.
		 *
		 * @param <T> type of the result
		 * @param error the exception of the computation
		 * @param reads the entities the computation read before the exception
		 */
		record Failure<T>(Exception error, Set<EntityState<?>> reads) implements Tracked<T> {}
	}

	/**
	 * The tracker of the computation that runs now on this thread, if any.
	 */
	private static final ScopedValue<ReadTracker> CURRENT = ScopedValue.newInstance();

	/**
	 * Message of the exception that wraps a {@link StackOverflowError} of a computation.
	 */
	private static final String OVERFLOW_MESSAGE = """
		The computation calls itself without end, so the stack overflowed. Look for a helper \
		method that calls itself without end.""";

	/**
	 * Entities read by the computation. Only the thread of the computation writes to it.
	 */
	private final Set<EntityState<?>> reads = new LinkedHashSet<>();

	/**
	 * Creates the tracker of one computation. Only {@link #track(Callable)} creates it.
	 */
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
	 * Runs the computation and records the entities it reads. An exception of the computation does
	 * not go to the caller. It goes into the result, together with the entities read before it. A
	 * {@link StackOverflowError} goes into the result too, wrapped in an exception.
	 *
	 * @param <T> type of the result
	 * @param computation the computation to run
	 * @return The value or the exception of the computation, with the entities it read
	 */
	static <T> Tracked<T> track(final Callable<T> computation) {

		final var tracker = new ReadTracker();

		try {

			final T value = ScopedValue
				.where(CURRENT, tracker)
				.call(computation::call);

			return tracker.success(value);

		} catch (final Exception e) {
			return tracker.failure(e);
		} catch (final StackOverflowError e) {

			// The computation calls itself without end, through a helper method. A call of a sensor
			// method returns a value and never calls the body again, so a sensor method alone is
			// never the cause. The stack is free again at this frame, so the error can be handled
			// like an exception. The sensor stays unknown, and the registry keeps working.

			final var overflow = new IllegalStateException(OVERFLOW_MESSAGE, e);

			return tracker.failure(overflow);
		}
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
	 * Makes the result of a computation that ended with a value. The value is a parameter, so this
	 * method cannot be called before the computation ends. Thus the reads are always complete,
	 * and nobody can take them too early by mistake.
	 *
	 * @param <T> type of the result
	 * @param value the value of the computation
	 * @return The value with an unmodifiable copy of the entities read
	 */
	private <T> Tracked<T> success(final T value) {

		final var copy = Set.copyOf(reads);
		final var tracked = new Tracked.Success<>(value, copy);

		return tracked;
	}

	/**
	 * Makes the result of a computation that ended with an exception. The exception is a
	 * parameter for the same reason as the value in {@link #success(Object)}.
	 *
	 * @param <T> type of the result
	 * @param error the exception of the computation
	 * @return The exception with an unmodifiable copy of the entities read before it
	 */
	private <T> Tracked<T> failure(final Exception error) {

		final var copy = Set.copyOf(reads);
		final var tracked = new Tracked.Failure<T>(error, copy);

		return tracked;
	}
}
