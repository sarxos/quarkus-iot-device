package com.github.sarxos.ha.mqtt;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;

import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.mqtt.OrphanDetector.DiscoveredEntity;


/**
 * Unit tests of {@link OrphanDetector}, without Quarkus. In the same package as the detector,
 * because the detector is package-private.
 */
class OrphanDetectorTest {

	private static final String AVAILABILITY = "home/app/availability";
	private static final String KNOWN = "homeassistant/number/boiler/comfort_temperature/config";
	private static final String REMOVED = "homeassistant/sensor/boiler/old_probe/config";
	private static final String LATE = "homeassistant/sensor/boiler/late_probe/config";

	@Test
	void test_selectsOnlyUnknownConfigs() {

		final var detector = new OrphanDetector();
		final var known = entity(KNOWN);
		final var removed = entity(REMOVED);

		detector.collect(known);
		detector.collect(removed);

		assertThat(detector.drain(Set.of(KNOWN))).containsExactly(removed);
	}

	@Test
	void test_ignoresConfigsAfterDrain() {

		final var detector = new OrphanDetector();

		detector.drain(Set.of());
		detector.collect(entity(LATE));

		assertThat(detector.isCollecting()).isFalse();
		assertThat(detector.drain(Set.of())).isEmpty();
	}

	@Test
	void test_endsDetectionWhenCancelled() {

		final var detector = new OrphanDetector();

		detector.collect(entity(REMOVED));
		detector.cancel();
		detector.collect(entity(LATE));

		assertThat(detector.isCollecting()).isFalse();
		assertThat(detector.drain(Set.of())).isEmpty();
	}

	private static DiscoveredEntity entity(final String configTopic) {
		return new DiscoveredEntity(configTopic, AVAILABILITY, null, null);
	}
}
