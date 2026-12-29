package com.github.sarxos.ha.deployment.websocket;

import static org.assertj.core.api.Assertions.assertThat;

import org.jboss.shrinkwrap.api.asset.StringAsset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.testdevice.TestGate;

import io.quarkus.test.QuarkusExtensionTest;


/**
 * An allowed origin with a path or without a scheme is a mistake that stops the start, because the
 * browser never sends such an origin. So is an allowed host that is not a host name.
 */
class WebSocketInvalidOriginTest {

	private static final String CONFIG = """
		quarkus.iot-device.access.allowed-origins = https://ha.example.com:99999,ha.example.com/lovelace
		quarkus.iot-device.access.allowed-hosts = [::1
		""";

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root
			.addClasses(TestGate.class)
			.addAsResource(new StringAsset(CONFIG), "application.properties"))
		.assertException(WebSocketInvalidOriginTest::isInvalidOrigin);

	@Test
	void test_startStops() {
		// The start exception is checked by the extension.
	}

	/**
	 * Checks that the error names the key and the expected form.
	 *
	 * @param error the start error
	 */
	private static void isInvalidOrigin(final Throwable error) {
		assertThat(error)
			.hasStackTraceContaining("quarkus.iot-device.access.allowed-origins")
			.hasStackTraceContaining("but it is 'ha.example.com/lovelace'")
			.hasStackTraceContaining("but it is 'https://ha.example.com:99999'")
			.hasStackTraceContaining("An allowed host must be a host name without a port, but it is '[::1'");
	}
}
