package pl.beczkochron;

import static java.time.Duration.ofSeconds;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
	DeviceProbe<Beczkochron> probe;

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
			.accept("upper_level", "80")
			.accept("lower_level", "20");
	}

	@Test
	void test_announcesEntitiesToHomeAssistant() {

		final var pump = published("homeassistant/switch/beczkochron_01/pump/config");

		assertTrue(pump.contains("\"command_topic\":\"home/beczkochron_01/pump/set\""), pump);
		assertTrue(pump.contains("\"availability_topic\":\"home/beczkochron/availability\""), pump);

		final var level = published("homeassistant/sensor/beczkochron_01/liquid_level/config");

		assertTrue(level.contains("\"device_class\":\"distance\""), level);
		assertTrue(level.contains("\"state_class\":\"measurement\""), level);

		final var tripped = published("homeassistant/binary_sensor/beczkochron_01/pump_tripped/config");

		assertTrue(tripped.contains("\"device_class\":\"problem\""), tripped);

		final var upper = published("homeassistant/number/beczkochron_01/upper_level/config");

		assertTrue(upper.contains("\"min\":0.0"), upper);
		assertTrue(upper.contains("\"max\":200.0"), upper);

		await()
			.atMost(ofSeconds(5))
			.until(() -> sent("home/beczkochron/availability").contains("online"));
	}

	@Test
	void test_publishesStateChanges() {

		probe.accept("upper_level", "75.5");

		await()
			.atMost(ofSeconds(5))
			.until(() -> sent("home/beczkochron_01/upper_level/state").contains("75.5"));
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

			assertTrue(snapshot != null, "No snapshot received");
			assertTrue(snapshot.contains("\"type\":\"snapshot\""), snapshot);
			assertTrue(snapshot.contains("\"id\":\"pump\""), snapshot);

			connection.sendTextAndAwait("{\"entity\":\"upper_level\",\"value\":\"70\"}");

			final var changed = next(messages, "\"entity\":\"upper_level\"");

			assertTrue(changed.contains("\"value\":70.0"), changed);
			probe.expect("upper_level", 70.0);

			connection.sendTextAndAwait("{\"entity\":\"lower_level\",\"value\":\"95\"}");

			final var rejected = next(messages, "\"type\":\"rejected\"");

			assertTrue(rejected.contains("Dolny poziom musi być niższy niż górny"), rejected);
			probe.expect("lower_level", 20.0);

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
