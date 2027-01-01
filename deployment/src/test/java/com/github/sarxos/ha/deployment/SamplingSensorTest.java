package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.runtime.DeviceModel;
import com.github.sarxos.ha.runtime.DeviceRegistry;
import com.github.sarxos.ha.runtime.EntityState;
import com.github.sarxos.ha.runtime.Ticker;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.inject.Inject;


/**
 * Sensor methods become entities, also when they come from a mixin interface, and the framework
 * calls them on ticks through invokers.
 * <p>
 * The device has no scope and nothing injects it, so the test also checks that the extension
 * makes device classes beans and keeps them. Ticks are disabled, the test fires them itself.
 */
class SamplingSensorTest {

	private static final EntityAddress CALLS = new EntityAddress("pump", "calls");

	private static final EntityAddress VERSION = new EntityAddress("pump", "version");

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Pump.class, Counted.class, Versioned.class))
		.overrideConfigKey("quarkus.iot-device.tick.enabled", "false");

	@Inject
	DeviceRegistry registry;

	@Inject
	DeviceModel model;

	@Inject
	Ticker ticker;

	@Test
	void test_describesSensorMethods() {

		final var calls = model.entity(CALLS);
		final var version = model.entity(VERSION);

		assertThat(calls.every()).isEqualTo(Duration.ofSeconds(2));
		assertThat(calls.valueType()).isEqualTo(Long.class);
		assertThat(version.every()).isEqualTo(Duration.ofSeconds(60));
		assertThat(version.valueType()).isEqualTo(String.class);
	}

	@Test
	void test_callsSensorMethodsAtStartAndThenEveryPeriod() {

		final var calls = entity(CALLS);
		final var version = entity(VERSION);

		// The start calls all methods. The method of the class overrides the default method of the
		// mixin, and the invoker calls the override.

		assertThat(calls.get()).isEqualTo(1L);
		assertThat(version.get()).isEqualTo("2");

		// The first tick calls all methods too.

		ticker.fire();
		assertThat(calls.get()).isEqualTo(2L);

		// Ticks come every second, so a period of 2s means every second tick.

		ticker.fire();
		assertThat(calls.get()).isEqualTo(3L);

		ticker.fire();
		assertThat(calls.get()).isEqualTo(3L);

		ticker.fire();
		assertThat(calls.get()).isEqualTo(4L);
	}

	private EntityState<?> entity(final EntityAddress address) {
		return registry
			.findEntity(address)
			.orElseThrow();
	}

	@HaDevice(
		id = "pump",
		name = "Pump")
	static class Pump implements Counted {

		private long calls;

		@Sampling(every = "2s")
		@Sensor(name = "Calls")
		long calls() {
			return ++calls;
		}

		@Override
		public String version() {
			return "2";
		}
	}

	interface Counted extends Versioned {
		// Adds nothing, so the mixin is found through a super-interface.
	}

	interface Versioned {

		@Sampling(every = "60s")
		@Sensor(name = "Version")
		default String version() {
			return "1";
		}
	}
}
