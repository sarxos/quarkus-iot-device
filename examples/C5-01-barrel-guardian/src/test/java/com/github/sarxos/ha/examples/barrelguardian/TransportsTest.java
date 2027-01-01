package com.github.sarxos.ha.examples.barrelguardian;

import static com.github.sarxos.ha.examples.barrelguardian.BarrelGuardianMeta.Entities.LOWER_LEVEL;
import static com.github.sarxos.ha.examples.barrelguardian.BarrelGuardianMeta.Entities.UPPER_LEVEL;
import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.net.URI;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.eclipse.microprofile.reactive.messaging.Message;
import org.eclipse.microprofile.reactive.messaging.spi.Connector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.common.http.TestHTTPResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.websockets.next.BasicWebSocketConnector;
import io.smallrye.reactive.messaging.memory.TestingConnector;
import io.smallrye.reactive.messaging.mqtt.SendingMqttMessageMetadata;
import jakarta.inject.Inject;


/**
 * What Home Assistant (MQTT) and the browser (WebSocket) see.
 */
@QuarkusTest
class TransportsTest {

	@Inject
	DeviceProbe<BarrelGuardian> probe;

	@Inject
	@Connector(TestingConnector.CONNECTOR)
	TestingConnector mqtt;

	@Inject
	BasicWebSocketConnector websocket;

	@TestHTTPResource("/")
	URI uri;

	@BeforeEach
	void reset() {
		probe
			.accept(UPPER_LEVEL, "80")
			.accept(LOWER_LEVEL, "20");
	}

	@Test
	void test_announcesEntitiesToHomeAssistant() {

		final var pump = published("homeassistant/switch/barrel_guardian/pump/config");

		assertThat(pump).contains("\"command_topic\":\"home/barrel_guardian/pump/set\"");
		assertThat(pump).contains("{\"topic\":\"home/barrel-guardian/availability\"}");
		assertThat(pump).contains("{\"topic\":\"home/barrel-guardian/barrel_guardian/availability\"}");
		assertThat(pump).contains("\"unique_id\":\"barrel_guardian_pump\"");
		assertThat(pump).contains("\"default_entity_id\":\"switch.barrel_guardian_pump\"");

		final var level = published("homeassistant/sensor/barrel_guardian/liquid_level/config");

		assertThat(level).contains("\"device_class\":\"distance\"");
		assertThat(level).contains("\"state_class\":\"measurement\"");

		final var tripped = published("homeassistant/binary_sensor/barrel_guardian/pump_tripped/config");

		assertThat(tripped).contains("\"device_class\":\"problem\"");
		assertThat(tripped).contains("\"default_entity_id\":\"binary_sensor.barrel_guardian_pump_tripped\"");

		final var upper = published("homeassistant/number/barrel_guardian/upper_level/config");

		assertThat(upper).contains("\"min\":0.0");
		assertThat(upper).contains("\"max\":200.0");
		assertThat(upper).contains("\"default_entity_id\":\"number.barrel_guardian_upper_level\"");

		await()
			.atMost(ofSeconds(5))
			.until(() -> sent("home/barrel-guardian/availability").contains("online"));
	}

	@Test
	void test_announcesMixinSensorsToHomeAssistant() {

		final var uptime = published("homeassistant/sensor/barrel_guardian/uptime/config");

		assertThat(uptime).contains("\"device_class\":\"duration\"");
		assertThat(uptime).contains("\"unit_of_measurement\":\"s\"");
		assertThat(uptime).contains("\"state_class\":\"total_increasing\"");
	}

	@Test
	void test_publishesStateChanges() {

		probe.accept(UPPER_LEVEL, "75.5");

		await()
			.atMost(ofSeconds(5))
			.until(() -> sent("home/barrel_guardian/upper_level/state").contains("75.5"));
	}

	@Test
	void test_browserGetsSnapshotChangesAndRejections() throws Exception {

		final var messages = new LinkedBlockingQueue<String>();
		final var connection = websocket
			.baseUri(uri)
			.path("/ws/device")
			.onTextMessage((c, message) -> messages.add(message))
			.connectAndAwait();

		try {

			final var snapshot = messages.poll(5, TimeUnit.SECONDS);

			assertThat(snapshot)
				.as("No snapshot received")
				.isNotNull();
			assertThat(snapshot).contains("\"type\":\"snapshot\"");
			assertThat(snapshot).contains("\"id\":\"pump\"");
			assertThat(snapshot).contains("\"writable\":true");
			assertThat(snapshot).contains("\"every\":\"1s\"");
			assertThat(snapshot).contains("\"device_class\":\"distance\"");
			assertThat(snapshot).contains("\"manufacturer\":");
			assertThat(snapshot).contains("\"bean_class\":\"com.github.sarxos.ha.examples.barrelguardian.BarrelGuardian\"");

			connection.sendTextAndAwait("{\"entity\":\"upper_level\",\"value\":\"70\"}");

			final var changed = next(messages, "\"entity\":\"upper_level\"");

			assertThat(changed).contains("\"value\":70.0");
			probe.expect(UPPER_LEVEL, 70.0);

			connection.sendTextAndAwait("{\"entity\":\"lower_level\",\"value\":\"95\"}");

			final var rejected = next(messages, "\"type\":\"rejected\"");

			assertThat(rejected).contains("Lower level must be below upper level");
			probe.expect(LOWER_LEVEL, 20.0);

		} finally {
			connection.closeAndAwait();
		}
	}

	private static String next(final LinkedBlockingQueue<String> messages, final String fragment)
		throws InterruptedException {

		for (String m = messages.poll(5, TimeUnit.SECONDS); m != null; m = messages.poll(5, TimeUnit.SECONDS)) {
			if (m.contains(fragment)) {
				return m;
			}
		}

		throw new AssertionError("No WebSocket message with " + fragment);
	}

	private String published(final String topic) {

		await()
			.atMost(ofSeconds(5))
			.until(() -> !sent(topic).isEmpty());

		return sent(topic).getLast();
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
}
