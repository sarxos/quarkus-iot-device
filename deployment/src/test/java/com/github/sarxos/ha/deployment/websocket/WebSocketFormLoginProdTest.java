package com.github.sarxos.ha.deployment.websocket;

import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.NO_BROKER;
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
 * With a form login the browser sends a cookie with the handshake. The endpoint must not ask for a
 * Basic login then, because the browser would open its own login window over the page.
 */
class WebSocketFormLoginProdTest {

	/**
	 * Quarkus Security, which every login extension brings. The test adds its own users
	 * ({@link TestUsers}) instead of a login extension.
	 */
	private static final Dependency SECURITY = Dependency.of("io.quarkus", "quarkus-security", Version.getVersion());

	private static final String CONFIG = """
		quarkus.iot-device.panel.always-include = true
		quarkus.http.auth.basic = true
		quarkus.http.auth.form.enabled = true
		""";

	@RegisterExtension
	static final QuarkusProdModeTest TEST = new QuarkusProdModeTest()
		.withApplicationRoot(root -> root
			.addClasses(TestGate.class, TestUsers.class)
			.addAsResource(new StringAsset(CONFIG), "application.properties"))
		.setApplicationName("web-socket-form-login-prod")
		.setApplicationVersion("1.0")
		.setForcedDependencies(List.of(SECURITY))
		.setRuntimeProperties(NO_BROKER)
		.setRun(true);

	@Test
	void test_endpointDoesNotAskForBasicLogin() throws Exception {

		final var handshake = open(Map.of());

		assertThat(handshake.status()).isEqualTo(401);
		assertThat(handshake.challenge()).isNull();
	}
}
