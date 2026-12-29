package com.github.sarxos.ha.examples.barrelguardian;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;


/**
 * Pump rules as a table. State and inputs give the next state. No Quarkus, no real time.
 */
class PumpLogicTest {

	private static final Instant T0 = Instant.parse("2026-01-01T00:00:00Z");
	private static final Duration MAX = Duration.ofSeconds(300);

	private static PumpInputs level(final double level, final long secondsAfterT0) {
		return new PumpInputs(level, 80, 20, MAX, T0.plusSeconds(secondsAfterT0));
	}

	static Stream<Arguments> automatic() {
		return Stream.of(
			// state, inputs, expected
			Arguments.of(new Pump.Off(), level(50, 0), new Pump.Off()),
			Arguments.of(new Pump.Off(), level(81, 0), new Pump.On(T0)),
			Arguments.of(new Pump.Off(), level(80, 0), new Pump.Off()),
			Arguments.of(new Pump.On(T0), level(50, 10), new Pump.On(T0)),
			Arguments.of(new Pump.On(T0), level(19, 10), new Pump.Off()),
			Arguments.of(new Pump.On(T0), level(20, 10), new Pump.On(T0)),
			Arguments.of(new Pump.On(T0), level(90, 299), new Pump.On(T0)),
			Arguments.of(new Pump.On(T0), level(90, 300), new Pump.Tripped(T0.plusSeconds(300))),
			Arguments.of(new Pump.On(T0), level(10, 300), new Pump.Tripped(T0.plusSeconds(300))),
			// Regression. Tripped pump must not start again while the level stays high.
			Arguments.of(new Pump.Tripped(T0), level(95, 400), new Pump.Tripped(T0)),
			Arguments.of(new Pump.Tripped(T0), level(50, 400), new Pump.Tripped(T0)),
			Arguments.of(new Pump.Tripped(T0), level(19, 400), new Pump.Off()));
	}

	@ParameterizedTest(name = "{0} + level {1} -> {2}")
	@MethodSource("automatic")
	void test_automatic(final Pump state, final PumpInputs inputs, final Pump expected) {

		final var next = PumpLogic.next(state, inputs);

		assertThat(next).isEqualTo(expected);
	}

	static Stream<Arguments> manual() {
		return Stream.of(
			Arguments.of(new Pump.Off(), true, new Pump.On(T0)),
			Arguments.of(new Pump.Off(), false, new Pump.Off()),
			Arguments.of(new Pump.On(T0), false, new Pump.Off()),
			Arguments.of(new Pump.On(T0), true, new Pump.On(T0)),
			Arguments.of(new Pump.Tripped(T0), true, new Pump.Tripped(T0)),
			Arguments.of(new Pump.Tripped(T0), false, new Pump.Tripped(T0)));
	}

	@ParameterizedTest(name = "{0} + command {1} -> {2}")
	@MethodSource("manual")
	void test_manual(final Pump state, final boolean on, final Pump expected) {

		final var inputs = level(50, 0);
		final var next = PumpLogic.command(state, on, inputs);

		assertThat(next).isEqualTo(expected);
	}
}
