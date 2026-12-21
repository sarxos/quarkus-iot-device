package com.github.sarxos.ha.deployment.panel;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;

import io.quarkus.test.QuarkusExtensionTest;
import io.quarkus.test.common.http.TestHTTPResource;


/**
 * Tests have the service panel, like dev mode. The page gets the path of the WebSocket endpoint
 * from the build.
 */
class PanelTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Lamp.class));

	/**
	 * Any device, so the application starts.
	 */
	@HaDevice(name = "Lamp")
	public static class Lamp {

		/**
		 * Light of the lamp, a switch.
		 */
		@Switch(name = "Light")
		State<Boolean> light;
	}

	@TestHTTPResource("/q/ha/")
	URI panel;

	@Test
	void test_servesPageWithWebSocketPath() throws Exception {

		final var response = get(panel);

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).contains("<meta name=\"ha-ws-path\" content=\"/ws/device\">");
	}

	@Test
	void test_servesScriptAndStyles() throws Exception {

		final var script = get(panel.resolve("panel.js"));
		final var styles = get(panel.resolve("panel.css"));

		assertThat(script.statusCode()).isEqualTo(200);
		assertThat(script.body()).contains("new WebSocket");
		assertThat(script.body()).contains("meta[name=\"ha-ws-path\"]");
		assertThat(styles.statusCode()).isEqualTo(200);
		assertThat(styles.body()).contains("--lumo-base-color");
	}

	/**
	 * Sends a GET request and waits for the response.
	 *
	 * @param uri the address
	 * @return Response with the body as text
	 * @throws Exception when the request fails
	 */
	static HttpResponse<String> get(final URI uri) throws Exception {
		try (final var client = HttpClient.newHttpClient()) {

			final var request = HttpRequest
				.newBuilder(uri)
				.build();

			return client.send(request, BodyHandlers.ofString());
		}
	}
}
