package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.runtime.DeviceRegistry;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.annotation.PostConstruct;
import jakarta.inject.Inject;


/**
 * A device is created at start, so its entities exist before the validation and the discovery.
 * The device class has only {@code @HaDevice}, and nothing injects it. The extension adds
 * {@code @Singleton} and {@code @Eager}, so the container creates the device at start.
 */
class EagerDeviceTest {

	private static final EntityAddress LAMP = new EntityAddress("lamp", "lamp");

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Lamp.class))
		.overrideConfigKey("quarkus.iot-device.tick.enabled", "false");

	@Inject
	DeviceRegistry registry;

	@Test
	void test_createsDeviceAtStart() {

		final var created = Lamp.created;
		final var registered = registry
			.findEntity(LAMP)
			.isPresent();

		assertThat(created)
			.as("The device was not created at start")
			.isTrue();
		assertThat(registered)
			.as("The entities of the device were not registered at start")
			.isTrue();
	}

	@HaDevice(
		id = "lamp",
		name = "Lamp")
	static class Lamp {

		static volatile boolean created;

		@Switch(name = "Lamp")
		State<Boolean> lamp;

		@PostConstruct
		void init() {
			created = true;
		}
	}
}
