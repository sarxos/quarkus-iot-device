package com.github.sarxos.ha.deployment.websocket;

import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.SWITCHING_PROTOCOLS;
import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.handshake;
import static org.assertj.core.api.Assertions.assertThat;

import org.jboss.shrinkwrap.api.asset.StringAsset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.testdevice.TestGate;
import com.github.sarxos.ha.deployment.testutils.WebSocketClient;

import io.quarkus.test.QuarkusExtensionTest;


/**
 * Behind a proxy that sets {@code X-Forwarded-Host}, the endpoint compares the page with the
 * forwarded host, when the proxy support of Quarkus is on.
 */
class WebSocketProxyTest {

	private static final String CONFIG = """
		quarkus.http.proxy.proxy-address-forwarding = true
		quarkus.http.proxy.enable-forwarded-host = true
		quarkus.iot-device.access.allowed-hosts = barrel.example.com
		""";

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root
			.addClasses(TestGate.class, WebSocketClient.class)
			.addAsResource(new StringAsset(CONFIG), "application.properties"));

	@Test
	void test_opensForPageOfForwardedHost() throws Exception {

		final var status = handshake("127.0.0.1:8081", "https://barrel.example.com", "barrel.example.com");

		assertThat(status).isEqualTo(SWITCHING_PROTOCOLS);
	}

	@Test
	void test_rejectsPublicForwardedHostAfterDnsRebinding() throws Exception {

		final var status = handshake("127.0.0.1:8081", "https://evil.example.com", "evil.example.com");

		assertThat(status).isEqualTo(403);
	}
}
