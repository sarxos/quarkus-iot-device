package com.github.sarxos.ha.deployment.panel;

import static com.github.sarxos.ha.deployment.panel.PanelTest.get;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;

import org.jboss.shrinkwrap.api.asset.StringAsset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.panel.PanelTest.Lamp;

import io.quarkus.test.QuarkusExtensionTest;
import io.quarkus.test.common.http.TestHTTPResource;


/**
 * An application under its own HTTP root path has the panel under that path too, and the page
 * connects to the WebSocket endpoint under that path.
 */
class PanelRootPathTest {

	private static final String CONFIG = """
		quarkus.http.root-path = /app
		""";

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root
			.addClasses(PanelTest.class, Lamp.class)
			.addAsResource(new StringAsset(CONFIG), "application.properties"));

	@TestHTTPResource("/")
	URI server;

	@Test
	void test_servesPageUnderRootPathWithWebSocketPath() throws Exception {

		final var panel = server.resolve("/app/q/ha/");
		final var response = get(panel);

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).contains("<meta name=\"ha-ws-path\" content=\"/app/ws/device\">");
	}

	@Test
	void test_servesAsyncApiDocumentUnderRootPath() throws Exception {

		final var document = server.resolve("/app/q/ha/asyncapi.json");
		final var response = get(document);

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).contains("\"asyncapi\" : \"3.0.0\"");
	}

	@Test
	void test_checksFilesBeforeUseUnderRootPath() throws Exception {

		final var script = server.resolve("/app/q/ha/main.js");
		final var response = get(script);

		assertThat(response.headers().allValues("Cache-Control")).containsExactly("no-cache");
	}
}
