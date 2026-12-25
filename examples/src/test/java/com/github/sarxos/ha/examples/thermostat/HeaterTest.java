package com.github.sarxos.ha.examples.thermostat;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.github.sarxos.ha.examples.thermostat.Heater.Heating;
import com.github.sarxos.ha.examples.thermostat.Heater.Idle;


/**
 * The logic of the heater alone, without Quarkus. Set point 21 and hysteresis 0.5 give a dead
 * band from 20.5 to 21.5, where the heater keeps its current state.
 */
class HeaterTest {

	@ParameterizedTest(name = "{1} at {0} degrees -> {2}")
	@CsvSource({
		"20.0, Idle,    Heating",
		"20.5, Idle,    Heating",
		"21.0, Idle,    Idle",
		"21.0, Heating, Heating",
		"21.5, Heating, Idle",
		"22.0, Heating, Idle"
	})
	void test_decidesWithHysteresis(final double temperature, final String current, final String expected) {

		final var heater = heater(current);

		final var next = heater.next(temperature, 21.0, 0.5);

		assertThat(next).isEqualTo(heater(expected));
	}

	/**
	 * Makes a state of the heater from its name in the table.
	 *
	 * @param name the simple name of the state
	 * @return The state
	 */
	private static Heater heater(final String name) {
		return switch (name) {
			case "Idle" -> new Idle();
			case "Heating" -> new Heating();
			default -> throw new IllegalArgumentException("Unknown state " + name);
		};
	}
}
