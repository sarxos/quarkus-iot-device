package com.github.sarxos.ha.examples.irrigation;

import static com.github.sarxos.ha.examples.irrigation.IrrigationMeta.Entities.LAWN;
import static com.github.sarxos.ha.examples.irrigation.IrrigationMeta.Entities.VEGETABLES;
import static com.github.sarxos.ha.examples.irrigation.IrrigationMeta.Entities.WATERING_TIME;
import static java.time.Duration.ofMinutes;
import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.runtime.CommandResult.Rejected;
import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;


/**
 * The rule of one zone at a time, and the end of the watering.
 */
@QuarkusTest
class IrrigationTest {

	@Inject
	DeviceProbe<Irrigation> probe;

	@Inject
	ValvesSim valves;

	@BeforeEach
	void reset() {
		probe
			.accept(LAWN, "OFF")
			.accept(VEGETABLES, "OFF")
			.accept(WATERING_TIME, "15");
	}

	@Test
	void test_opensValveOfZone() {

		probe.accept(LAWN, "ON");

		assertThat(valves.openZones()).containsExactly(Zone.LAWN);
	}

	@Test
	void test_refusesSecondZone() {

		probe.accept(LAWN, "ON");

		final var result = probe.command(VEGETABLES, "ON");

		assertThat(result).isInstanceOfSatisfying(Rejected.class, rejected -> assertThat(rejected.reason())
			.contains("Only one zone can be watered at a time"));

		probe
			.expect(LAWN, true)
			.expect(VEGETABLES, false);

		assertThat(valves.openZones()).containsExactly(Zone.LAWN);
	}

	@Test
	void test_opensOtherZoneAfterFirstIsClosed() {

		probe
			.accept(LAWN, "ON")
			.accept(LAWN, "OFF")
			.accept(VEGETABLES, "ON");

		assertThat(valves.openZones()).containsExactly(Zone.VEGETABLES);
	}

	@Test
	void test_closesValveAfterWateringTime() {

		probe
			.accept(VEGETABLES, "ON")
			.advance(ofMinutes(15).minus(ofSeconds(1)))
			.expect(VEGETABLES, true)
			.advance(ofSeconds(1))
			.expect(VEGETABLES, false);

		assertThat(valves.openZones()).isEmpty();
	}
}
