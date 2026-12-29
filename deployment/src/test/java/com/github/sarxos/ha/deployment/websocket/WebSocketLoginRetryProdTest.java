package com.github.sarxos.ha.deployment.websocket;

import static com.github.sarxos.ha.deployment.testutils.TestUsers.OPERATOR;
import static com.github.sarxos.ha.deployment.testutils.TestUsers.PASSWORD;
import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.NO_BROKER;
import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.SWITCHING_PROTOCOLS;
import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.basic;
import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.open;
import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.jboss.shrinkwrap.api.asset.StringAsset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.testdevice.TestGate;
import com.github.sarxos.ha.deployment.testutils.TestUsers;

import io.quarkus.builder.Version;
import io.quarkus.maven.dependency.Dependency;
import io.quarkus.test.LogFile;
import io.quarkus.test.QuarkusProdModeTest;


/**
 * The first handshake of the service panel comes without a login, and the browser repeats it with the
 * login when the server asks for it. This is normal, so the log has a warning only when the login
 * does not follow.
 */
class WebSocketLoginRetryProdTest {

	/**
	 * Quarkus Security, which every login extension brings. The test adds its own users
	 * ({@link TestUsers}) instead of a login extension.
	 */
	private static final Dependency SECURITY = Dependency.of("io.quarkus", "quarkus-security", Version.getVersion());

	private static final String CONFIG = """
		quarkus.iot-device.panel.always-include = true
		quarkus.http.auth.basic = true
		""";

	@RegisterExtension
	static final QuarkusProdModeTest TEST = new QuarkusProdModeTest()
		.withApplicationRoot(root -> root
			.addClasses(TestGate.class, TestUsers.class)
			.addAsResource(new StringAsset(CONFIG), "application.properties"))
		.setApplicationName("web-socket-login-retry-prod")
		.setApplicationVersion("1.0")
		.setLogFileName("web-socket-login-retry-prod.log")
		.setForcedDependencies(List.of(SECURITY))
		.setRuntimeProperties(NO_BROKER)
		.setRun(true);

	/**
	 * Start of the warning about a handshake without a login.
	 */
	private static final String WARNING = "WebSocket handshake without a login rejected";

	/**
	 * Log of the started production application.
	 */
	@LogFile
	Path log;

	/**
	 * Both cases are in one test, because the warning comes only once in the life of the application.
	 */
	@Test
	void test_warnsOnlyWhenLoginDoesNotFollow() throws Exception {

		connectLikeBrowser();
		connectLikeBrowser();

		assertThat(Files.readString(log)).doesNotContain(WARNING);

		open(Map.of());
		open(Map.of());

		assertThat(Files.readString(log)).contains(WARNING);
	}

	/**
	 * Opens the endpoint like the panel in a browser - first without a login, then with it.
	 *
	 * @throws Exception when the server does not answer
	 */
	private static void connectLikeBrowser() throws Exception {

		final var first = open(Map.of());
		final var second = open(Map.of("Authorization", basic(OPERATOR, PASSWORD)));

		assertThat(first.status()).isEqualTo(401);
		assertThat(second.status()).isEqualTo(SWITCHING_PROTOCOLS);
	}
}
