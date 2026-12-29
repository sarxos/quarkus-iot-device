package com.github.sarxos.ha.deployment.websocket;

import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.EVIL;
import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.PANEL;
import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.SWITCHING_PROTOCOLS;
import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.getStatus;
import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.handshake;
import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.open;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.jboss.shrinkwrap.api.asset.StringAsset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.github.sarxos.ha.deployment.testdevice.TestGate;
import com.github.sarxos.ha.deployment.testutils.WebSocketClient;

import io.quarkus.test.QuarkusExtensionTest;


/**
 * Tests, like dev mode, check the origin of a browser page, but need no login. Without a login the
 * endpoint also refuses public host names that are not configured (DNS rebinding).
 */
class WebSocketOriginTest {

	private static final String CONFIG = """
		quarkus.iot-device.access.allowed-origins = https://ha.example.com
		quarkus.iot-device.access.allowed-hosts = barrel.example.com
		""";

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root
			.addClasses(TestGate.class, WebSocketClient.class)
			.addAsResource(new StringAsset(CONFIG), "application.properties"));

	@Test
	void test_opensForClientWithoutOrigin() throws Exception {

		final var handshake = open(Map.of());

		assertThat(handshake.status()).isEqualTo(SWITCHING_PROTOCOLS);
		assertThat(handshake.message()).contains("snapshot");
	}

	@Test
	void test_opensForPageOfOwnHost() throws Exception {

		final var handshake = open(Map.of("Origin", "http://localhost:8081"));

		assertThat(handshake.status()).isEqualTo(SWITCHING_PROTOCOLS);
	}

	@Test
	void test_opensForAllowedOrigin() throws Exception {

		final var handshake = open(Map.of("Origin", "https://ha.example.com"));

		assertThat(handshake.status()).isEqualTo(SWITCHING_PROTOCOLS);
	}

	@Test
	void test_rejectsPageOfOtherHost() throws Exception {

		final var handshake = open(Map.of("Origin", EVIL));

		assertThat(handshake.status()).isEqualTo(403);
	}

	@Test
	void test_rejectsPublicHostAfterDnsRebinding() throws Exception {

		final var status = handshake("evil.example.com:8081", "http://evil.example.com:8081");

		assertThat(status).isEqualTo(403);
	}

	@Test
	void test_opensForConfiguredHost() throws Exception {

		final var status = handshake("barrel.example.com:8081", "http://barrel.example.com:8081");

		assertThat(status).isEqualTo(SWITCHING_PROTOCOLS);
	}

	@Test
	void test_opensForPrivateHost() throws Exception {

		final var status = handshake("barrel.local:8081", "http://barrel.local:8081");

		assertThat(status).isEqualTo(SWITCHING_PROTOCOLS);
	}

	/**
	 * The AsyncAPI document follows the same rule. A browser sends no {@code Origin} with a request to
	 * the own host, so only the host name counts.
	 */
	@ParameterizedTest
	@CsvSource({
		"evil.example.com:8081,   403",
		"barrel.example.com:8081, 200",
		"barrel.local:8081,       200",
		"127.0.0.1:8081,          200"
	})
	void test_asyncApiDocumentChecksHost(final String host, final int expected) throws Exception {

		final var document = PANEL.resolve("asyncapi.json");
		final var status = getStatus(document, host, null);

		assertThat(status).isEqualTo(expected);
	}

	@Test
	void test_opensForClientWithoutOriginOnPublicHost() throws Exception {

		final var status = handshake("evil.example.com:8081", null);

		assertThat(status).isEqualTo(SWITCHING_PROTOCOLS);
	}
}
