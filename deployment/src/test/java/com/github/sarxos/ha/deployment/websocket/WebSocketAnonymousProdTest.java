package com.github.sarxos.ha.deployment.websocket;

import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.EVIL;
import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.NO_BROKER;
import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.PANEL;
import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.SWITCHING_PROTOCOLS;
import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.get;
import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.open;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.jboss.shrinkwrap.api.asset.StringAsset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.testdevice.TestGate;

import io.quarkus.test.QuarkusProdModeTest;


/**
 * With {@code quarkus.iot-device.ws.allow-anonymous=true} a production build opens the endpoint for
 * a page of the application without a login, for example in a trusted network, and needs no login
 * extension. The origin is still checked.
 */
class WebSocketAnonymousProdTest {

	private static final String CONFIG = """
		quarkus.iot-device.ws.enabled = true
		quarkus.iot-device.ws.allow-anonymous = true
		""";

	@RegisterExtension
	static final QuarkusProdModeTest TEST = new QuarkusProdModeTest()
		.withApplicationRoot(root -> root
			.addClasses(TestGate.class)
			.addAsResource(new StringAsset(CONFIG), "application.properties"))
		.setApplicationName("web-socket-anonymous-prod")
		.setApplicationVersion("1.0")
		.setRuntimeProperties(NO_BROKER)
		.setRun(true);

	@Test
	void test_opensWithoutLogin() throws Exception {

		final var handshake = open(Map.of());

		assertThat(handshake.status()).isEqualTo(SWITCHING_PROTOCOLS);
	}

	@Test
	void test_rejectsPageOfOtherHost() throws Exception {

		final var handshake = open(Map.of("Origin", EVIL));

		assertThat(handshake.status()).isEqualTo(403);
	}

	@Test
	void test_hasNoPanelWithoutItsSwitch() throws Exception {

		final var response = get(PANEL, Map.of());

		assertThat(response.statusCode()).isEqualTo(404);
	}
}
