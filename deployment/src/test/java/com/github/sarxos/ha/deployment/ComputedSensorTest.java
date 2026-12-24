package com.github.sarxos.ha.deployment;

import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.util.List;

import org.eclipse.microprofile.reactive.messaging.Message;
import org.eclipse.microprofile.reactive.messaging.spi.Connector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.Computing;
import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.SensorDeviceClass;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.runtime.DeviceModel;
import com.github.sarxos.ha.runtime.DeviceRegistry;

import io.quarkus.test.QuarkusExtensionTest;
import io.smallrye.reactive.messaging.memory.TestingConnector;
import io.smallrye.reactive.messaging.mqtt.SendingMqttMessageMetadata;
import jakarta.inject.Inject;


/**
 * A sensor method without {@code every} is a computed sensor. It becomes an entity, Home Assistant
 * gets its discovery, and the framework calculates it once at start. The device has no scope and
 * nothing injects it.
 */
class ComputedSensorTest {

	private static final EntityAddress VOLUME = new EntityAddress("tank", "volume");

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Tank.class));

	@Inject
	DeviceRegistry registry;

	@Inject
	DeviceModel model;

	@Inject
	@Connector(TestingConnector.CONNECTOR)
	TestingConnector mqtt;

	@Test
	void test_describesComputedSensor() {

		final var volume = model.entity(VOLUME);

		assertThat(volume.isComputed()).isTrue();
		assertThat(volume.isSampling()).isFalse();
		assertThat(volume.every()).isNull();
		assertThat(volume.valueType()).isEqualTo(Double.class);
	}

	@Test
	void test_calculatesComputedSensorAtStart() {

		final var volume = registry
			.findEntity(VOLUME)
			.orElseThrow();

		// The level starts at 40 cm, and one centimeter of the tank holds 2.5 liters.

		assertThat(volume.get()).isEqualTo(100.0);
	}

	@Test
	void test_announcesComputedSensorToHomeAssistant() {

		final var topic = "homeassistant/sensor/tank/volume/config";

		await()
			.atMost(ofSeconds(5))
			.until(() -> !sent(topic).isEmpty());

		final var config = sent(topic).getLast();

		assertThat(config).contains("\"unit_of_measurement\":\"L\"");
		assertThat(config).contains("\"device_class\":\"volume\"");
		assertThat(config).contains("\"default_entity_id\":\"sensor.tank_volume\"");
	}

	private List<String> sent(final String topic) {
		return mqtt
			.<String> outgoing("ha-out")
			.sent()
			.stream()
			.filter(message -> isSentTo(message, topic))
			.map(Message::getPayload)
			.toList();
	}

	private static boolean isSentTo(final Message<?> message, final String topic) {
		return message
			.getMetadata(SendingMqttMessageMetadata.class)
			.map(SendingMqttMessageMetadata::getTopic)
			.map(topic::equals)
			.orElse(false);
	}

	@HaDevice(
		id = "tank",
		name = "Tank")
	static class Tank {

		@Numeric(
			name = "Level",
			unit = "cm",
			max = 200,
			initial = 40)
		State<Double> level;

		@Computing
		@Sensor(
			name = "Volume",
			unit = "L",
			deviceClass = SensorDeviceClass.VOLUME)
		double volume() {
			return level.get() * 2.5;
		}
	}
}
