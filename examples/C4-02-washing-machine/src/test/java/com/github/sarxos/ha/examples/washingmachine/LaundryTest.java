package com.github.sarxos.ha.examples.washingmachine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import java.time.Duration;
import java.time.Instant;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.github.sarxos.ha.examples.washingmachine.Laundry.Idle;
import com.github.sarxos.ha.examples.washingmachine.Laundry.Pausing;
import com.github.sarxos.ha.examples.washingmachine.Laundry.Ready;
import com.github.sarxos.ha.examples.washingmachine.Laundry.Washing;


/**
 * All rules of the laundry as a table. It needs no Quarkus, so it runs in milliseconds.
 */
class LaundryTest {

	private static final boolean WORKING = true;
	private static final boolean QUIET = false;

	private static final Duration LONGEST_PAUSE = Duration.ofMinutes(3);
	private static final Instant START = Instant.parse("2026-12-28T10:00:00Z");
	private static final Instant NOW = Instant.parse("2026-12-28T11:00:00Z");
	private static final Instant MINUTE_AGO = NOW.minus(Duration.ofMinutes(1));
	private static final Instant LONG_AGO = NOW.minus(LONGEST_PAUSE);

	static Stream<Arguments> steps() {
		return Stream.of(
			arguments(new Idle(), QUIET, new Idle()),
			arguments(new Idle(), WORKING, new Washing(NOW)),
			arguments(new Washing(START), WORKING, new Washing(START)),
			arguments(new Washing(START), QUIET, new Pausing(START, NOW)),
			arguments(new Pausing(START, MINUTE_AGO), QUIET, new Pausing(START, MINUTE_AGO)),
			arguments(new Pausing(START, MINUTE_AGO), WORKING, new Washing(START)),
			arguments(new Pausing(START, LONG_AGO), QUIET, new Ready(START, LONG_AGO)),
			arguments(new Ready(START, LONG_AGO), QUIET, new Ready(START, LONG_AGO)),
			arguments(new Ready(START, LONG_AGO), WORKING, new Washing(NOW)));
	}

	@ParameterizedTest
	@MethodSource("steps")
	void test_next(final Laundry laundry, final boolean isWorking, final Laundry expected) {
		assertThat(laundry.next(isWorking, LONGEST_PAUSE, NOW)).isEqualTo(expected);
	}
}
