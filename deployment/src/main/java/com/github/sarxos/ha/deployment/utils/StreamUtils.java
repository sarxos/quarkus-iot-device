package com.github.sarxos.ha.deployment.utils;

import static java.util.function.Function.identity;

import java.util.Arrays;
import java.util.stream.Stream;


/**
 * Stream tools for superheroes JDK forgot to ship.
 */
public final class StreamUtils {

	private StreamUtils() {
		// You don't like streams? Go home.
	}

	/**
	 * Joins any number of streams into one. {@link Stream#concat} takes only two.
	 *
	 * @param <T> the type of the elements
	 * @param streams the streams to join
	 * @return All elements, in the order of the given streams
	 */
	@SafeVarargs
	public static <T> Stream<T> concat(final Stream<? extends T>... streams) {
		return Arrays
			.stream(streams)
			.flatMap(identity());
	}
}
