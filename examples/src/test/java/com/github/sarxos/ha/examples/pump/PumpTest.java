package com.github.sarxos.ha.examples.pump;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.github.sarxos.ha.examples.pump.Pump.Off;
import com.github.sarxos.ha.examples.pump.Pump.Running;
import com.github.sarxos.ha.examples.pump.Pump.Tripped;


/**
 * The logic of the pump alone, without Quarkus. The pump starts at 80 cm, stops at 20 cm, and
 * runs at most 10 minutes. A running pump started at the same moment, and the step comes the
 * given number of minutes later.
 *
 * @author Bartosz Firyn (sarxos)
 */
class PumpTest {

	private static final Instant START = Instant.parse("2026-06-01T06:00:00Z");
	private static final Duration MAX_RUNTIME = Duration.ofMinutes(10);

	@ParameterizedTest(name = "{0}, {1} cm, after {2} min -> {3}")
	@CsvSource({
		"Off,      79,  0, Off",
		"Off,      80,  0, Running",
		"Off,      10,  0, Off",
		"Running,  50,  5, Running",
		"Running,  20,  5, Off",
		"Running,  50,  9, Running",
		"Running,  50, 10, Tripped",
		"Running,  20, 10, Off",
		"Tripped,  90,  0, Tripped",
		"Tripped,  20,  0, Off"
	})
	void test_decidesNextState(
		final String current,
		final double level,
		final long minutes,
		final String expected) {

		final var now = START.plus(Duration.ofMinutes(minutes));

		final var next = state(current).next(level, 80, 20, MAX_RUNTIME, now);

		assertThat(next.getClass().getSimpleName()).isEqualTo(expected);
	}

	/**
	 * Makes a state from its name in the table. A running pump started at {@link #START}.
	 *
	 * @param name the simple name of the state
	 * @return The state
	 */
	private static Pump state(final String name) {
		return switch (name) {
			case "Off" -> new Off();
			case "Running" -> new Running(START);
			case "Tripped" -> new Tripped();
			default -> throw new IllegalArgumentException("Unknown state " + name);
		};
	}
}
