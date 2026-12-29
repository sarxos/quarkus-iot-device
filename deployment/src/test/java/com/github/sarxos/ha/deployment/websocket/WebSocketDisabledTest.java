package com.github.sarxos.ha.deployment.websocket;

import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.PANEL;
import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.get;
import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.open;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.jboss.shrinkwrap.api.asset.StringAsset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.testdevice.TestGate;
import com.github.sarxos.ha.deployment.testutils.WebSocketClient;

import io.quarkus.test.QuarkusExtensionTest;


/**
 * With {@code quarkus.iot-device.ws.enabled=false} even tests, like dev mode, have no device
 * endpoint and no service panel. The application talks only over MQTT.
 */
class WebSocketDisabledTest {

	private static final String CONFIG = """
		quarkus.iot-device.ws.enabled = false
		""";

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root
			.addClasses(TestGate.class, WebSocketClient.class)
			.addAsResource(new StringAsset(CONFIG), "application.properties"));

	@Test
	void test_hasNoEndpoint() throws Exception {

		final var handshake = open(Map.of());

		assertThat(handshake.status()).isEqualTo(404);
	}

	@Test
	void test_hasNoPanel() throws Exception {

		final var response = get(PANEL, Map.of());

		assertThat(response.statusCode()).isEqualTo(404);
	}
}
