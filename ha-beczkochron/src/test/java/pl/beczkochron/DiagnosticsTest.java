package pl.beczkochron;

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
	DeviceProbe<Beczkochron> probe;

	@Test
	void test_publishesMixinSensorsEveryMinute() {

		probe.advance(ofSeconds(60));

		final Long uptime = probe.get("uptime");
		final Long freeMemory = probe.get("free_memory");

		assertThat(uptime).isNotNull();
		assertThat(freeMemory).isPositive();
	}
}
