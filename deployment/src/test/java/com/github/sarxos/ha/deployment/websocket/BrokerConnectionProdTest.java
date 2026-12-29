package com.github.sarxos.ha.deployment.websocket;

import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.open;
import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.util.Map;

import org.jboss.shrinkwrap.api.asset.StringAsset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.testdevice.TestGate;
import com.github.sarxos.ha.deployment.testutils.TestBroker;

import io.quarkus.test.QuarkusProdModeTest;


/**
 * The application tells a page whether it is connected to the MQTT broker. It starts without a
 * broker, finds the broker that starts later, and notices that the broker is gone. Other tests have
 * the testing connector, which has no connection, so this one runs a production application with the
 * real connector.
 */
class BrokerConnectionProdTest {

	private static final String CONFIG = """
		quarkus.iot-device.ws.enabled = true
		quarkus.iot-device.ws.allow-anonymous = true
		""";

	/**
	 * Port of the broker. The application knows it from the start.
	 */
	private static final int PORT = TestBroker.freePort();

	@RegisterExtension
	static final QuarkusProdModeTest TEST = new QuarkusProdModeTest()
		.withApplicationRoot(root -> root
			.addClasses(TestGate.class)
			.addAsResource(new StringAsset(CONFIG), "application.properties"))
		.setApplicationName("broker-connection-prod")
		.setApplicationVersion("1.0")
		.setRuntimeProperties(Map.of(
			"mp.messaging.connector.smallrye-mqtt.host", "127.0.0.1",
			"mp.messaging.connector.smallrye-mqtt.port", String.valueOf(PORT)))
		.setRun(true);

	@Test
	void test_followsBroker() throws Exception {

		assertThat(snapshot()).contains("\"mqtt_connected\":false");

		try (final var _ = TestBroker.start(PORT)) {
			awaitConnected(true);
		}

		awaitConnected(false);

		// The same application connects again to a broker that comes back.

		try (final var _ = TestBroker.start(PORT)) {
			awaitConnected(true);
		}
	}

	private static void awaitConnected(final boolean expected) {
		await()
			.atMost(ofSeconds(20))
			.untilAsserted(() -> assertThat(snapshot()).contains("\"mqtt_connected\":" + expected));
	}

	/**
	 * Opens the endpoint like a page that loads now, and returns the first message.
	 */
	private static String snapshot() throws Exception {
		return open(Map.of()).message();
	}
}
