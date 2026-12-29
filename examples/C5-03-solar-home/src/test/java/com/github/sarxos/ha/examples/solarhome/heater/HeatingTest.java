package com.github.sarxos.ha.examples.solarhome.heater;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import java.time.Instant;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.github.sarxos.ha.examples.solarhome.heater.Heating.Off;
import com.github.sarxos.ha.examples.solarhome.heater.Heating.On;


/**
 * All rules of the water heater as a table. The target is 55 degrees, so the heater starts at 52.
 */
class HeatingTest {

	private static final boolean SUN = true;
	private static final boolean NO_SUN = false;
	private static final double TARGET = 55;
	private static final Instant NOW = Instant.parse("2026-12-28T12:00:00Z");
	private static final Instant A_MOMENT_AGO = NOW.minusSeconds(5);
	private static final Instant LONG_AGO = NOW.minusSeconds(60);

	static Stream<Arguments> steps() {
		return Stream.of(
			arguments(new Off(), SUN, 50, new On(NOW)),
			arguments(new Off(), SUN, 52, new On(NOW)),
			arguments(new Off(), SUN, 53, new Off()),
			arguments(new Off(), NO_SUN, 50, new Off()),
			arguments(new On(LONG_AGO), SUN, 54, new On(LONG_AGO)),
			arguments(new On(LONG_AGO), SUN, 55, new Off()),
			arguments(new On(LONG_AGO), NO_SUN, 50, new Off()),
			arguments(new On(A_MOMENT_AGO), NO_SUN, 50, new On(A_MOMENT_AGO)),
			arguments(new On(A_MOMENT_AGO), NO_SUN, 55, new Off()));
	}

	@ParameterizedTest
	@MethodSource("steps")
	void test_next(
		final Heating heating,
		final boolean hasEnergy,
		final double temperature,
		final Heating expected) {

		assertThat(heating.next(hasEnergy, temperature, TARGET, NOW)).isEqualTo(expected);
	}
}
