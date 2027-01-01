package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.Source;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.runtime.CommandResult;
import com.github.sarxos.ha.runtime.DeviceRegistry;
import com.github.sarxos.ha.runtime.Ticker;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * A probe whose native library is missing stops only its own device. The application starts, a tick
 * reaches all devices, and the other device works.
 */
class InitializingLinkageErrorTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Aquarium.class, Lamp.class, Gpio.class))
		.overrideConfigKey("quarkus.iot-device.tick.enabled", "false");

	/**
	 * An aquarium that reads the broken library in both ways, from a field and from a method.
	 */
	@HaDevice(
		id = "aquarium",
		name = "Aquarium")
	static class Aquarium {

		@Inject
		Gpio gpio;

		@Sampling(every = "1s")
		@Sensor(name = "Temperature")
		State<Double> temperature = Source.of(Gpio::read);

		@Switch(name = "Pump")
		State<Boolean> pump;

		@Sampling(every = "1s")
		@Sensor(name = "Level")
		double level() {
			return gpio.read();
		}
	}

	@HaDevice(
		id = "lamp",
		name = "Lamp")
	static class Lamp {

		@Switch(name = "Light")
		State<Boolean> light;
	}

	/**
	 * A bean that uses a native library that is not installed.
	 */
	@Singleton
	static class Gpio {

		double read() {
			throw new UnsatisfiedLinkError("no gpio in java.library.path");
		}
	}

	@Inject
	DeviceRegistry registry;

	@Inject
	Ticker ticker;

	@Test
	void test_otherDevicesWorkWithoutNativeLibrary() {

		ticker.fire();

		assertThat(command("lamp", "light")).isInstanceOf(CommandResult.Accepted.class);
		assertThat(command("aquarium", "pump"))
			.isInstanceOfSatisfying(CommandResult.Rejected.class, result -> assertThat(result.reason())
				.contains("aquarium.temperature", "aquarium.level"));
	}

	private CommandResult command(final String device, final String entity) {
		return registry.command(new EntityAddress(device, entity), "ON", "test");
	}
}
