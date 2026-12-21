package com.github.sarxos.ha.deployment.websocket;

import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.NO_BROKER;
import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.open;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.testdevice.TestGate;

import io.quarkus.test.QuarkusProdModeTest;


/**
 * A production build without a page that needs it has no device endpoint, so nothing controls
 * devices from a browser.
 */
class WebSocketProdTest {

	@RegisterExtension
	static final QuarkusProdModeTest TEST = new QuarkusProdModeTest()
		.withApplicationRoot(root -> root.addClasses(TestGate.class))
		.setApplicationName("web-socket-prod")
		.setApplicationVersion("1.0")
		.setRuntimeProperties(NO_BROKER)
		.setRun(true);

	@Test
	void test_hasNoEndpoint() throws Exception {

		final var handshake = open(Map.of());

		assertThat(handshake.status()).isEqualTo(404);
	}
}
