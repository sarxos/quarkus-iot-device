package com.github.sarxos.ha.examples.gardenlamp;

import static com.github.sarxos.ha.examples.gardenlamp.GardenLampMeta.Entities.AUTO_OFF;
import static com.github.sarxos.ha.examples.gardenlamp.GardenLampMeta.Entities.LAMP;
import static java.time.Duration.ofHours;
import static java.time.Duration.ofMinutes;
import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;


/**
 * Commands sent exactly as Home Assistant sends them, and a relay that follows the lamp entity
 * whoever changes it.
 */
@QuarkusTest
class GardenLampTest {

	@Inject
	DeviceProbe<GardenLamp> probe;

	@Inject
	RelaySim relay;

	@BeforeEach
	void reset() {
		probe
			.accept(AUTO_OFF, "0")
			.accept(LAMP, "OFF");
	}

	@Test
	void test_commandFromHomeAssistantMovesRelay() {

		probe
			.accept(LAMP, "ON")
			.expect(LAMP, true);

		assertThat(relay.isClosed()).isTrue();

		probe
			.accept(LAMP, "OFF")
			.expect(LAMP, false);

		assertThat(relay.isClosed()).isFalse();
	}

	@Test
	void test_switchesOffAfterAutoOffTime() {

		probe
			.accept(AUTO_OFF, "5")
			.accept(LAMP, "ON")
			.advance(ofMinutes(5).minus(ofSeconds(1)))
			.expect(LAMP, true)
			.advance(ofSeconds(1))
			.expect(LAMP, false);

		assertThat(relay.isClosed()).isFalse();
	}

	@Test
	void test_staysOnWhenAutoOffIsDisabled() {
		probe
			.accept(LAMP, "ON")
			.advance(ofHours(1))
			.expect(LAMP, true);
	}

	@Test
	void test_rejectsAutoOffOutsideRange() {
		probe
			.reject(AUTO_OFF, "300")
			.reject(AUTO_OFF, "-5")
			.reject(LAMP, "MAYBE")
			.expect(AUTO_OFF, 0);
	}
}
