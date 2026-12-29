package com.github.sarxos.ha.deployment.panel;

import static com.github.sarxos.ha.deployment.testutils.TestUsers.OPERATOR;
import static com.github.sarxos.ha.deployment.testutils.TestUsers.PASSWORD;
import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.NO_BROKER;
import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.SWITCHING_PROTOCOLS;
import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.basic;
import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.get;
import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.open;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.jboss.shrinkwrap.api.asset.StringAsset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.github.sarxos.ha.deployment.testdevice.TestGate;
import com.github.sarxos.ha.deployment.testutils.TestUsers;

import io.quarkus.builder.Version;
import io.quarkus.maven.dependency.Dependency;
import io.quarkus.test.LogFile;
import io.quarkus.test.QuarkusProdModeTest;


/**
 * A production build under its own HTTP root path needs a login for the panel and for the device
 * endpoint. A permission path that starts with a slash must contain the root path, because Quarkus
 * does not add it. A permission for {@code /q/ha} instead of {@code /app/q/ha} matches nothing, and
 * then the panel opens without a login.
 */
class PanelRootPathLoginProdTest {

	/**
	 * Quarkus Security, which every login extension brings. The test adds its own users
	 * ({@link TestUsers}) instead of a login extension.
	 */
	private static final Dependency SECURITY = Dependency.of("io.quarkus", "quarkus-security", Version.getVersion());

	/**
	 * Address of the panel under the HTTP root path.
	 */
	private static final URI PANEL = URI.create("http://localhost:8081/app/q/ha/");

	/**
	 * Address of the device endpoint under the HTTP root path.
	 */
	private static final URI WEB_SOCKET = URI.create("ws://localhost:8081/app/ws/device");

	private static final String CONFIG = """
		quarkus.http.root-path = /app
		quarkus.iot-device.panel.always-include = true
		quarkus.http.auth.basic = true
		""";

	@RegisterExtension
	static final QuarkusProdModeTest TEST = new QuarkusProdModeTest()
		.withApplicationRoot(root -> root
			.addClasses(TestGate.class, TestUsers.class)
			.addAsResource(new StringAsset(CONFIG), "application.properties"))
		.setApplicationName("panel-root-path-login-prod")
		.setApplicationVersion("1.0")
		.setLogFileName("panel-root-path-login-prod.log")
		.setForcedDependencies(List.of(SECURITY))
		.setRuntimeProperties(NO_BROKER)
		.setRun(true);

	/**
	 * Log of the started production application.
	 */
	@LogFile
	Path log;

	@ParameterizedTest
	@ValueSource(strings = { "", "main.js", "asyncapi.json" })
	void test_panelNeedsLogin(final String file) throws Exception {

		final var uri = PANEL.resolve(file);
		final var anonymous = get(uri, Map.of());
		final var operator = get(uri, Map.of("Authorization", basic(OPERATOR, PASSWORD)));

		assertThat(anonymous.statusCode()).isEqualTo(401);
		assertThat(operator.statusCode()).isEqualTo(200);
	}

	@Test
	void test_endpointNeedsLogin() throws Exception {

		final var handshake = open(WEB_SOCKET, Map.of());

		assertThat(handshake.status()).isEqualTo(401);
	}

	/**
	 * The user copies the permission path from the warning, so it must work under the root path. The
	 * warning comes with the second handshake, because after the first one the browser can still
	 * repeat it with a login.
	 */
	@Test
	void test_warningNamesPathUnderRootPath() throws Exception {

		open(WEB_SOCKET, Map.of());
		open(WEB_SOCKET, Map.of());

		final var content = Files.readString(log);

		assertThat(content).contains("quarkus.http.auth.permission.<name>.paths=/app/ and");
	}

	@Test
	void test_endpointOpensForLoggedInUser() throws Exception {

		final var handshake = open(WEB_SOCKET, Map.of("Authorization", basic(OPERATOR, PASSWORD)));

		assertThat(handshake.status()).isEqualTo(SWITCHING_PROTOCOLS);
		assertThat(handshake.message()).contains("snapshot");
	}
}
