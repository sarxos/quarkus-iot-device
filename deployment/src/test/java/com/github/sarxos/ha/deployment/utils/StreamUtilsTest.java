package com.github.sarxos.ha.deployment.utils;

import static com.github.sarxos.ha.deployment.utils.StreamUtils.concat;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.Stream;

import org.junit.jupiter.api.Test;


/**
 * The joined stream keeps the order of the streams, because the build reports problems in it.
 */
class StreamUtilsTest {

	@Test
	void test_joinsStreamsInOrder() {

		final var first = Stream.of("a", "b");
		final var second = Stream.<String> empty();
		final var third = Stream.of("c");

		assertThat(concat(first, second, third)).containsExactly("a", "b", "c");
	}
}
