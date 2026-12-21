package com.github.sarxos.ha.deployment.panel;

import static com.github.sarxos.ha.deployment.panel.PanelTest.get;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusProdModeTest;


/**
 * A production build has no service panel by default, because the panel changes entity values
 * without a login.
 */
class PanelProdTest {

	/**
	 * Address of the panel in the started production application.
	 */
	static final URI PANEL = URI.create("http://localhost:8081/q/ha/");

	/**
	 * Points MQTT to a closed port, so the production application never talks to a real broker.
	 */
	static final Map<String, String> NO_BROKER = Map.of(
		"mp.messaging.connector.smallrye-mqtt.host", "127.0.0.1",
		"mp.messaging.connector.smallrye-mqtt.port", "1");

	@RegisterExtension
	static final QuarkusProdModeTest TEST = new QuarkusProdModeTest()
		.withApplicationRoot(root -> root.addClasses(PanelTest.Lamp.class))
		.setApplicationName("panel-prod")
		.setApplicationVersion("1.0")
		.setRuntimeProperties(NO_BROKER)
		.setRun(true);

	@Test
	void test_hasNoPanel() throws Exception {

		final var response = get(PANEL);

		assertThat(response.statusCode()).isEqualTo(404);
	}

	@Test
	void test_hasNoAsyncApiDocument() throws Exception {

		final var document = PANEL.resolve("asyncapi.json");
		final var response = get(document);

		assertThat(response.statusCode()).isEqualTo(404);
	}
}
