package com.github.sarxos.ha.examples.hellonumber;

import static com.github.sarxos.ha.examples.hellonumber.HelloNumberMeta.Entities.COFFEES_TODAY;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;


/**
 * Sends numbers as Home Assistant does, inside and outside the allowed range.
 */
@QuarkusTest
class HelloNumberTest {

	@Inject
	DeviceProbe<HelloNumber> probe;

	@BeforeEach
	void reset() {
		probe.accept(COFFEES_TODAY, "1");
	}

	@ParameterizedTest
	@ValueSource(ints = { 0, 4, 10 })
	void test_acceptsNumberInRange(final int coffees) {
		probe
			.accept(COFFEES_TODAY, String.valueOf(coffees))
			.expect(COFFEES_TODAY, coffees);
	}

	@ParameterizedTest
	@ValueSource(strings = { "-1", "11", "many" })
	void test_refusesEverythingElse(final String coffees) {
		probe
			.reject(COFFEES_TODAY, coffees)
			.expect(COFFEES_TODAY, 1);
	}
}
