package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.api.BinarySensorDeviceClass.BATTERY_CHARGING;
import static com.github.sarxos.ha.api.StateClass.MEASUREMENT;
import static com.github.sarxos.ha.deployment.RetainedStates.publishedTo;
import static org.assertj.core.api.Assertions.assertThat;

import org.eclipse.microprofile.reactive.messaging.spi.Connector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.BinarySensorDeviceClass;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.SensorDeviceClass;
import com.github.sarxos.ha.api.State;

import io.quarkus.test.QuarkusExtensionTest;
import io.smallrye.reactive.messaging.memory.TestingConnector;
import jakarta.inject.Inject;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;


/**
 * Home Assistant displays a battery icon in the list of devices when it finds an entity with the
 * right device class. So the discovery config must have exactly the names Home Assistant looks
 * for, {@code battery} and {@code battery_charging}.
 */
class BatteryDiscoveryTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Remote.class, RetainedStates.class));

	/**
	 * Device powered by a battery, with one entity of each battery device class.
	 */
	@HaDevice(name = "Remote")
	static class Remote {

		/**
		 * Charge left in the battery.
		 */
		@Sensor(
			name = "Battery level",
			unit = "%",
			deviceClass = SensorDeviceClass.BATTERY,
			stateClass = MEASUREMENT)
		State<Integer> level;

		/**
		 * ON when the battery is low.
		 */
		@BinarySensor(
			name = "Battery low",
			deviceClass = BinarySensorDeviceClass.BATTERY)
		State<Boolean> low;

		/**
		 * ON when the battery is charging.
		 */
		@BinarySensor(
			name = "Charging",
			deviceClass = BATTERY_CHARGING)
		State<Boolean> charging;
	}

	@Inject
	@Connector(TestingConnector.CONNECTOR)
	TestingConnector mqtt;

	@Inject
	ObjectMapper mapper;

	@Test
	void test_announcesBatteryLevel() {

		final var config = config("homeassistant/sensor/remote/level/config");

		assertThat(config.path("device_class").stringValue()).isEqualTo("battery");
		assertThat(config.path("unit_of_measurement").stringValue()).isEqualTo("%");
	}

	@Test
	void test_announcesLowBattery() {

		final var config = config("homeassistant/binary_sensor/remote/low/config");

		assertThat(config.path("device_class").stringValue()).isEqualTo("battery");
	}

	@Test
	void test_announcesBatteryCharging() {

		final var config = config("homeassistant/binary_sensor/remote/charging/config");

		assertThat(config.path("device_class").stringValue()).isEqualTo("battery_charging");
	}

	/**
	 * Returns the discovery config the application published at start.
	 *
	 * @param topic the discovery topic of the entity
	 * @return Config sent to Home Assistant
	 */
	private JsonNode config(final String topic) {

		final var payloads = publishedTo(mqtt, topic);

		assertThat(payloads).isNotEmpty();

		return mapper.readTree(payloads.getFirst());
	}
}
