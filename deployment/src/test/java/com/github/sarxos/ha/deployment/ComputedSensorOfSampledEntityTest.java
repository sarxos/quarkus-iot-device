package com.github.sarxos.ha.deployment;

import static org.apache.commons.lang3.BooleanUtils.isTrue;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.Computing;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Source;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.runtime.Ticker;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * A computed sensor reads a sampling entity - a field with {@code Source.of(...)}. The framework
 * computes the sensor for the first time at start. The field must hold its entity state by then,
 * because a read of the bare source fails, and the sensor would never be computed again.
 */
class ComputedSensorOfSampledEntityTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Freezer.class, Thermostat.class))
		.overrideConfigKey("quarkus.iot-device.tick.enabled", "false");

	/**
	 * A freezer whose alarm depends only on a sampled value.
	 */
	@HaDevice(
		id = "freezer",
		name = "Freezer")
	static class Freezer {

		@Sampling(every = "1s")
		@BinarySensor(name = "Warm")
		State<Boolean> warm = Source.of(Thermostat::isWarm);

		@Computing
		@BinarySensor(name = "Alarm")
		boolean alarm() {
			return isTrue(warm.get());
		}
	}

	/**
	 * Says that the freezer is warm.
	 */
	@Singleton
	static class Thermostat {

		boolean isWarm() {
			return true;
		}
	}

	@Inject
	Freezer freezer;

	@Inject
	Ticker ticker;

	@Test
	void test_computesSensorAtStartAndAfterSample() {

		assertThat(freezer.alarm()).isFalse();

		ticker.fire();

		assertThat(freezer.alarm()).isTrue();
	}
}
