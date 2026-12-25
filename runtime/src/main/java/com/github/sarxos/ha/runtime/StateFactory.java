package com.github.sarxos.ha.runtime;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.time.Instant;


/**
 * Creates states of reducers from their classes, for example the initial state from
 * {@code @Reducer(initial = Heater.Idle.class)}. A state class has one of two constructors, and
 * the extension checks it at build time:
 * <ul>
 * <li>a constructor with one {@link Instant} parameter, which gets the time of creation, for
 * example {@code record Off(Instant since)},</li>
 * <li>a constructor without parameters, for example {@code record Idle()}.</li>
 * </ul>
 *
 * @author Bartosz Firyn (sarxos)
 */
final class StateFactory {

	private StateFactory() {
		// One factory method, nothing to keep.
	}

	/**
	 * Creates a state. The constructor with the time wins over the one without parameters.
	 *
	 * @param type the class of the state
	 * @param now the time of creation, for the constructor with an {@link Instant}
	 * @return New state
	 * @throws IllegalStateException when the class has none of the two constructors, or the
	 *             constructor fails
	 */
	static Object create(final Class<?> type, final Instant now) {
		try {
			return createWithTime(type, now);
		} catch (final NoSuchMethodException _) {
			return createWithoutTime(type);
		}
	}

	/**
	 * Creates a state with its constructor that takes the time.
	 *
	 * @param type the class of the state
	 * @param now the time of creation
	 * @return New state
	 * @throws NoSuchMethodException when the class has no such constructor
	 */
	private static Object createWithTime(final Class<?> type, final Instant now) throws NoSuchMethodException {

		final var constructor = type.getDeclaredConstructor(Instant.class);

		return newInstance(constructor, now);
	}

	/**
	 * Creates a state with its constructor without parameters.
	 *
	 * @param type the class of the state
	 * @return New state
	 */
	private static Object createWithoutTime(final Class<?> type) {
		try {
			final var constructor = type.getDeclaredConstructor();
			return newInstance(constructor);
		} catch (final NoSuchMethodException e) {
			throw new IllegalStateException("""
				State %s has no constructor without parameters and no constructor with one \
				Instant parameter, so the framework cannot create it.""".formatted(type.getName()), e);
		}
	}

	/**
	 * Calls a constructor. A state class can be package private, so the constructor is made
	 * accessible first.
	 *
	 * @param constructor the constructor of the state
	 * @param arguments the arguments of the constructor
	 * @return New state
	 */
	private static Object newInstance(final Constructor<?> constructor, final Object... arguments) {
		try {
			constructor.setAccessible(true);
			return constructor.newInstance(arguments);
		} catch (final InstantiationException | IllegalAccessException | InvocationTargetException e) {
			throw new IllegalStateException("Constructor " + constructor + " of a reducer state failed.", e);
		}
	}
}
