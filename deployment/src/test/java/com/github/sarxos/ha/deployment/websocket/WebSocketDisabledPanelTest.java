package com.github.sarxos.ha.deployment.websocket;

import static org.assertj.core.api.Assertions.assertThat;

import org.jboss.shrinkwrap.api.asset.StringAsset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.errors.PanelWithoutWebSocketException;
import com.github.sarxos.ha.deployment.testdevice.TestGate;

import io.quarkus.test.QuarkusExtensionTest;


/**
 * The service panel talks over the device endpoint, so asking for the panel and disabling the
 * endpoint at the same time stops the build.
 */
class WebSocketDisabledPanelTest {

	private static final String CONFIG = """
		ha.ws.enabled = false
		ha.panel.always-include = true
		""";

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root
			.addClasses(TestGate.class)
			.addAsResource(new StringAsset(CONFIG), "application.properties"))
		.assertException(WebSocketDisabledPanelTest::isPanelWithoutWebSocket);

	@Test
	void test_buildStops() {
		// The build exception is checked by the extension.
	}

	/**
	 * Checks that the error names both keys.
	 *
	 * @param error the build error
	 */
	private static void isPanelWithoutWebSocket(final Throwable error) {
		assertThat(error)
			.hasStackTraceContaining(PanelWithoutWebSocketException.class.getName())
			.hasStackTraceContaining("ha.ws.enabled=false")
			.hasStackTraceContaining("ha.panel.always-include=true");
	}
}
