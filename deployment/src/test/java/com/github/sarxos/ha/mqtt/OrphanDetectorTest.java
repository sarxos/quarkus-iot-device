package com.github.sarxos.ha.mqtt;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.mqtt.OrphanDetector.DiscoveredEntity;


/**
 * Unit tests of {@link OrphanDetector}, without Quarkus. In the same package as the detector,
 * because the detector is package-private.
 */
class OrphanDetectorTest {

	private static final Instant START = Instant.parse("2026-12-13T12:00:00Z");
	private static final Instant DEADLINE = START.plusSeconds(3);

	private static final String AVAILABILITY = "home/app/availability";
	private static final String KNOWN = "homeassistant/number/boiler/comfort_temperature/config";
	private static final String REMOVED = "homeassistant/sensor/boiler/old_probe/config";
	private static final String LATE = "homeassistant/sensor/boiler/late_probe/config";

	@Test
	void test_selectsOnlyUnknownConfigs() {

		final var detector = new OrphanDetector();
		final var known = entity(KNOWN);
		final var removed = entity(REMOVED);

		detector.start(DEADLINE);
		detector.collect(known);
		detector.collect(removed);

		assertThat(detector.drain(Set.of(KNOWN))).containsExactly(removed);
	}

	@Test
	void test_collectsConfigsBeforeStart() {

		final var detector = new OrphanDetector();
		final var removed = entity(REMOVED);

		detector.collect(removed);
		detector.start(DEADLINE);

		assertThat(detector.drain(Set.of())).containsExactly(removed);
	}

	@Test
	void test_ignoresConfigsAfterDrain() {

		final var detector = new OrphanDetector();

		detector.start(DEADLINE);
		detector.drain(Set.of());
		detector.collect(entity(LATE));

		assertThat(detector.isCollecting()).isFalse();
		assertThat(detector.drain(Set.of())).isEmpty();
	}

	@Test
	void test_isOverOnceFromDeadlineUntilDrain() {

		final var detector = new OrphanDetector();

		assertThat(detector.isOver(DEADLINE)).isFalse();

		detector.start(DEADLINE);

		assertThat(detector.isOver(START)).isFalse();
		assertThat(detector.isOver(DEADLINE)).isTrue();

		detector.drain(Set.of());

		assertThat(detector.isOver(DEADLINE.plusSeconds(1))).isFalse();
	}

	@Test
	void test_endsDetectionWhenCancelled() {

		final var detector = new OrphanDetector();

		detector.start(DEADLINE);
		detector.collect(entity(REMOVED));
		detector.cancel();
		detector.collect(entity(LATE));

		assertThat(detector.isOver(DEADLINE)).isFalse();
		assertThat(detector.isCollecting()).isFalse();
		assertThat(detector.drain(Set.of())).isEmpty();
	}

	private static DiscoveredEntity entity(final String configTopic) {
		return new DiscoveredEntity(configTopic, AVAILABILITY, null);
	}
}
