package com.github.sarxos.ha.examples.roomclimate;

import static com.github.sarxos.ha.examples.roomclimate.BathroomProbeSim.AMPLITUDE;
import static com.github.sarxos.ha.examples.roomclimate.BathroomProbeSim.AVERAGE_HUMIDITY;
import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;


/**
 * Both rooms take their entities from {@link RoomClimate}. The logic of the mixin is checked in one
 * room only, because it is the same code in both. The other tests check that every room has its own
 * values.
 */
@QuarkusTest
class RoomClimateTest {

	@Inject
	DeviceProbe<Bathroom> bathroom;

	@Inject
	DeviceProbe<Cellar> cellar;

	/**
	 * Lets the sensors of the bathroom follow the probe again. The cellar is never held.
	 */
	@AfterEach
	void releaseSensors() {
		bathroom
			.release(BathroomMeta.Entities.TEMPERATURE)
			.release(BathroomMeta.Entities.HUMIDITY);
	}

	@Test
	void test_readsProbeOfEachRoom() {

		// Both rooms share one clock, so one probe moves the time for both of them.

		bathroom
			.advance(ofSeconds(10))
			.expect(BathroomMeta.Entities.TEMPERATURE, BathroomProbeSim.TEMPERATURE);

		final Double humidity = bathroom.get(BathroomMeta.Entities.HUMIDITY);

		assertThat(humidity).isBetween(AVERAGE_HUMIDITY - AMPLITUDE, AVERAGE_HUMIDITY + AMPLITUDE);

		cellar
			.expect(CellarMeta.Entities.TEMPERATURE, CellarProbeSim.TEMPERATURE)
			.expect(CellarMeta.Entities.HUMIDITY, CellarProbeSim.HUMIDITY);
	}

	@ParameterizedTest
	@CsvSource({
		"20, 100, 20.0",
		"20, 50, 10.0",
		"23, 71, 17.2"
	})
	void test_computesDewPoint(
		final double temperature,
		final double humidity,
		final double dewPoint) {

		bathroom
			.hold(BathroomMeta.Entities.TEMPERATURE, temperature)
			.hold(BathroomMeta.Entities.HUMIDITY, humidity)
			.expect(BathroomMeta.Entities.DEW_POINT, dewPoint);
	}

	@ParameterizedTest
	@CsvSource({
		"50, false",
		"70, false",
		"71, true"
	})
	void test_warnsAboutMould(final double humidity, final boolean isRisk) {
		bathroom
			.hold(BathroomMeta.Entities.HUMIDITY, humidity)
			.expect(BathroomMeta.Entities.MOULD_RISK, isRisk);
	}

	@Test
	void test_roomsStaySeparate() {

		bathroom.advance(ofSeconds(10));

		bathroom
			.hold(BathroomMeta.Entities.HUMIDITY, 40.0)
			.expect(BathroomMeta.Entities.MOULD_RISK, false);

		cellar
			.expect(CellarMeta.Entities.HUMIDITY, CellarProbeSim.HUMIDITY)
			.expect(CellarMeta.Entities.MOULD_RISK, true);
	}
}
