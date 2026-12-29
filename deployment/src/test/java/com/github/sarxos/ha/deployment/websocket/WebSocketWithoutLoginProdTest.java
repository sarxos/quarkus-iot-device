package com.github.sarxos.ha.deployment.websocket;

import static org.assertj.core.api.Assertions.assertThat;

import org.jboss.shrinkwrap.api.asset.StringAsset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.errors.UnsecuredWebSocketException;
import com.github.sarxos.ha.deployment.testdevice.TestGate;

import io.quarkus.test.QuarkusProdModeTest;


/**
 * A production build with the device endpoint but without a login extension stops, unless
 * anonymous users are allowed on purpose.
 */
class WebSocketWithoutLoginProdTest {

	private static final String CONFIG = """
		quarkus.iot-device.ws.enabled = true
		""";

	@RegisterExtension
	static final QuarkusProdModeTest TEST = new QuarkusProdModeTest()
		.withApplicationRoot(root -> root
			.addClasses(TestGate.class)
			.addAsResource(new StringAsset(CONFIG), "application.properties"))
		.setApplicationName("web-socket-without-login-prod")
		.setApplicationVersion("1.0")
		.assertBuildException(WebSocketWithoutLoginProdTest::isUnsecuredWebSocket);

	@Test
	void test_buildStops() {
		// The build exception is checked by the extension.
	}

	/**
	 * Checks that the build stopped because of the missing login, with a message that says how to
	 * fix it. ArC reports a validation error as text of a build exception, so the check reads the
	 * stack trace.
	 *
	 * @param error the build error
	 */
	private static void isUnsecuredWebSocket(final Throwable error) {
		assertThat(error)
			.hasStackTraceContaining(UnsecuredWebSocketException.class.getName())
			.hasStackTraceContaining("quarkus.iot-device.ws.allow-anonymous=true")
			.hasStackTraceContaining("quarkus-elytron-security-properties-file")
			.hasStackTraceContaining("quarkus.oidc.application-type=web-app");
	}
}
