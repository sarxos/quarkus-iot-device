package com.github.sarxos.ha.examples.barrelguardian;

import static com.github.sarxos.ha.examples.barrelguardian.BarrelGuardianMeta.Entities.FREE_MEMORY;
import static com.github.sarxos.ha.examples.barrelguardian.BarrelGuardianMeta.Entities.UPTIME;
import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;


/**
 * The device implements the diagnostics mixin, so it has the mixin sensors without any code of its
 * own. The framework calls the sensor methods every minute.
 */
@QuarkusTest
class DiagnosticsTest {

	@Inject
	DeviceProbe<BarrelGuardian> probe;

	@Test
	void test_publishesMixinSensorsEveryMinute() {

		probe.advance(ofSeconds(60));

		final Long uptime = probe.get(UPTIME);
		final Long freeMemory = probe.get(FREE_MEMORY);

		assertThat(uptime).isNotNull();
		assertThat(freeMemory).isPositive();
	}
}
