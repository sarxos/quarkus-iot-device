package com.github.sarxos.ha.deployment.websocket;

import static com.github.sarxos.ha.deployment.testutils.TestUsers.GUEST;
import static com.github.sarxos.ha.deployment.testutils.TestUsers.OPERATOR;
import static com.github.sarxos.ha.deployment.testutils.TestUsers.PASSWORD;
import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.EVIL;
import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.NO_BROKER;
import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.PANEL;
import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.SWITCHING_PROTOCOLS;
import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.basic;
import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.challengeOf;
import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.get;
import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.getStatus;
import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.open;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.jboss.shrinkwrap.api.asset.StringAsset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.testdevice.TestGate;
import com.github.sarxos.ha.deployment.testutils.TestUsers;

import io.quarkus.builder.Version;
import io.quarkus.maven.dependency.Dependency;
import io.quarkus.test.QuarkusProdModeTest;


/**
 * A production build with the service panel needs a login for the panel page and for the device
 * endpoint, and a role when the configuration names one.
 */
class WebSocketLoginProdTest {

	/**
	 * Quarkus Security, which every login extension brings. The test adds its own users
	 * ({@link TestUsers}) instead of a login extension.
	 */
	private static final Dependency SECURITY = Dependency.of("io.quarkus", "quarkus-security", Version.getVersion());

	private static final String CONFIG = """
		quarkus.iot-device.panel.always-include = true
		quarkus.iot-device.access.roles-allowed = operator
		quarkus.http.auth.basic = true
		quarkus.http.auth.realm = barrel
		""";

	@RegisterExtension
	static final QuarkusProdModeTest TEST = new QuarkusProdModeTest()
		.withApplicationRoot(root -> root
			.addClasses(TestGate.class, TestUsers.class)
			.addAsResource(new StringAsset(CONFIG), "application.properties"))
		.setApplicationName("web-socket-login-prod")
		.setApplicationVersion("1.0")
		.setForcedDependencies(List.of(SECURITY))
		.setRuntimeProperties(NO_BROKER)
		.setRun(true);

	@Test
	void test_panelPageNeedsLogin() throws Exception {

		final var anonymous = get(PANEL, Map.of());
		final var operator = get(PANEL, Map.of("Authorization", basic(OPERATOR, PASSWORD)));

		assertThat(anonymous.statusCode()).isEqualTo(401);
		assertThat(operator.statusCode()).isEqualTo(200);
	}

	@Test
	void test_panelPageNeedsRole() throws Exception {

		final var guest = get(PANEL, Map.of("Authorization", basic(GUEST, PASSWORD)));

		assertThat(guest.statusCode()).isEqualTo(403);
	}

	@Test
	void test_asyncApiDocumentNeedsLoginAndRole() throws Exception {

		final var document = PANEL.resolve("asyncapi.json");
		final var anonymous = get(document, Map.of());
		final var guest = get(document, Map.of("Authorization", basic(GUEST, PASSWORD)));
		final var operator = get(document, Map.of("Authorization", basic(OPERATOR, PASSWORD)));

		assertThat(anonymous.statusCode()).isEqualTo(401);
		assertThat(guest.statusCode()).isEqualTo(403);
		assertThat(operator.statusCode()).isEqualTo(200);
	}

	/**
	 * A browser does not send the login to a foreign name, so with a login every host name is fine.
	 */
	@Test
	void test_asyncApiDocumentWithLoginAllowsPublicHost() throws Exception {

		final var document = PANEL.resolve("asyncapi.json");
		final var status = getStatus(document, "barrel.example.com:8081", basic(OPERATOR, PASSWORD));

		assertThat(status).isEqualTo(200);
	}

	@Test
	void test_endpointNeedsLogin() throws Exception {

		final var handshake = open(Map.of());

		assertThat(handshake.status()).isEqualTo(401);
	}

	/**
	 * A browser keeps one login for each realm. It repeats the handshake with the login of the panel
	 * page only when the endpoint asks for a login of the same realm as the page.
	 */
	@Test
	void test_endpointAsksForLoginOfPanelPage() throws Exception {

		final var page = get(PANEL, Map.of());
		final var expected = challengeOf(page);
		final var handshake = open(Map.of());

		assertThat(handshake.challenge())
			.contains("realm=\"barrel\"")
			.isEqualToIgnoringCase(expected);
	}

	/**
	 * A page of another origin must not make the browser ask the user for a password.
	 */
	@Test
	void test_endpointDoesNotAskOtherOriginForLogin() throws Exception {

		final var handshake = open(Map.of("Origin", EVIL));

		assertThat(handshake.status()).isEqualTo(403);
		assertThat(handshake.challenge()).isNull();
	}

	@Test
	void test_endpointOpensForUserWithRole() throws Exception {

		final var handshake = open(Map.of("Authorization", basic(OPERATOR, PASSWORD)));

		assertThat(handshake.status()).isEqualTo(SWITCHING_PROTOCOLS);
		assertThat(handshake.message())
			.contains("snapshot")
			.doesNotContain("bean_class");
	}

	@Test
	void test_endpointNeedsRole() throws Exception {

		final var handshake = open(Map.of("Authorization", basic(GUEST, PASSWORD)));

		assertThat(handshake.status()).isEqualTo(403);
	}

	@Test
	void test_endpointRejectsOtherOriginAlsoWithLogin() throws Exception {

		final var handshake = open(Map.of(
			"Authorization", basic(OPERATOR, PASSWORD),
			"Origin", EVIL));

		assertThat(handshake.status()).isEqualTo(403);
	}
}
