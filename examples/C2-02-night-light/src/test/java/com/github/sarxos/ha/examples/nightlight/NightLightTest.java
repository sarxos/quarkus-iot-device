package com.github.sarxos.ha.examples.nightlight;

import static com.github.sarxos.ha.examples.nightlight.NightLightMeta.Entities.LIGHT;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;


/**
 * An observer gets an event only when the value really changes.
 */
@QuarkusTest
class NightLightTest {

	@Inject
	DeviceProbe<NightLight> probe;

	@Inject
	ChangeRecorder recorder;

	@BeforeEach
	void reset() {
		probe.accept(LIGHT, "OFF");
		recorder.drain();
	}

	@Test
	void test_observerGetsEachChange() {

		probe
			.accept(LIGHT, "ON")
			.accept(LIGHT, "OFF");

		assertThat(recorder.drain()).containsExactly(true, false);
	}

	@Test
	void test_sameValueIsNoChange() {

		probe
			.accept(LIGHT, "ON")
			.accept(LIGHT, "ON");

		assertThat(recorder.drain()).containsExactly(true);
	}
}
