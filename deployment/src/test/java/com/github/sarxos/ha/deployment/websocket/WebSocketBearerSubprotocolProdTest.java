package com.github.sarxos.ha.deployment.websocket;

import static com.github.sarxos.ha.deployment.testutils.BuildLogs.fromWebSocketProcessor;
import static com.github.sarxos.ha.deployment.testutils.TestTokens.ISSUER;
import static com.github.sarxos.ha.deployment.testutils.TestTokens.publicKey;
import static com.github.sarxos.ha.deployment.testutils.TestTokens.tokenOf;
import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.NO_BROKER;
import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.SWITCHING_PROTOCOLS;
import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.openWithSubprotocols;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.jboss.shrinkwrap.api.asset.StringAsset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.testdevice.TestGate;

import io.quarkus.builder.Version;
import io.quarkus.maven.dependency.Dependency;
import io.quarkus.test.ProdBuildResults;
import io.quarkus.test.ProdModeTestResults;
import io.quarkus.test.QuarkusProdModeTest;


/**
 * A page of the application can send a bearer token to the device endpoint as the name of a
 * subprotocol. Quarkus copies it to the {@code Authorization} header before it checks the login. The
 * build logs no warning then, because the application chose this way on purpose.
 */
class WebSocketBearerSubprotocolProdTest {

	/**
	 * Login with a bearer token.
	 */
	private static final Dependency JWT = Dependency.of("io.quarkus", "quarkus-smallrye-jwt", Version.getVersion());

	/**
	 * Subprotocol that the server accepts. The server must accept one of the subprotocols of the
	 * page, and it never accepts the one with the token.
	 */
	private static final String CARRIER = "bearer-token-carrier";

	/**
	 * Subprotocol with a header, encoded like {@code encodeURIComponent} of JavaScript does it. The
	 * decoded text is {@code quarkus-http-upgrade#Authorization#Bearer} with a space and the token.
	 */
	private static final String AUTHORIZATION = "quarkus-http-upgrade%%23Authorization%%23Bearer%%20%s";

	private static final String CONFIG = """
		quarkus.iot-device.ws.enabled = true
		quarkus.websockets-next.server.propagate-subprotocol-headers = true
		quarkus.websockets-next.server.supported-subprotocols = %s
		mp.jwt.verify.issuer = %s
		mp.jwt.verify.publickey = %s
		""".formatted(CARRIER, ISSUER, publicKey());

	@RegisterExtension
	static final QuarkusProdModeTest TEST = new QuarkusProdModeTest()
		.withApplicationRoot(root -> root
			.addClasses(TestGate.class)
			.addAsResource(new StringAsset(CONFIG), "application.properties"))
		.setApplicationName("web-socket-bearer-subprotocol-prod")
		.setApplicationVersion("1.0")
		.setForcedDependencies(List.of(JWT))
		.setLogRecordPredicate(fromWebSocketProcessor())
		.setRuntimeProperties(NO_BROKER)
		.setRun(true);

	/**
	 * Result of the build with its log.
	 */
	@ProdBuildResults
	ProdModeTestResults results;

	@Test
	void test_buildDoesNotWarn() {

		final var records = results.getRetainedBuildLogRecords();

		assertThat(records).isEmpty();
	}

	@Test
	void test_endpointOpensForTokenInSubprotocol() throws Exception {

		final var token = tokenOf("bobek");
		final var handshake = openWithSubprotocols(CARRIER, AUTHORIZATION.formatted(token));

		assertThat(handshake.status()).isEqualTo(SWITCHING_PROTOCOLS);
		assertThat(handshake.message()).contains("snapshot");
	}

	@Test
	void test_endpointRejectsWrongToken() throws Exception {

		final var handshake = openWithSubprotocols(CARRIER, AUTHORIZATION.formatted("wrong"));

		assertThat(handshake.status()).isEqualTo(401);
	}

	@Test
	void test_endpointNeedsToken() throws Exception {

		final var handshake = openWithSubprotocols(CARRIER);

		assertThat(handshake.status()).isEqualTo(401);
	}
}
