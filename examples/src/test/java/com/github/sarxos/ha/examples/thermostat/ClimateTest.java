package com.github.sarxos.ha.examples.thermostat;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;


/**
 * The decision alone, without Quarkus. Set point 21 and hysteresis 0.5 give a dead band from 20.5
 * to 21.5, where the heater keeps its current state.
 */
class ClimateTest {

	@ParameterizedTest(name = "{0} degrees, heating {1} -> {2}")
	@CsvSource({
		"20.0, false, true",
		"20.5, false, true",
		"21.0, false, false",
		"21.0, true, true",
		"21.5, true, false",
		"22.0, true, false"
	})
	void test_decidesWithHysteresis(final double temperature, final boolean heating, final boolean expected) {

		final var climate = new Climate(temperature, 21.0, 0.5);

		final var decision = climate.heating(heating);

		assertThat(decision).isEqualTo(expected);
	}
}
