package com.github.sarxos.ha.deployment.panel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.InstanceOfAssertFactories.STRING;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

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

	/**
	 * Import of another panel module, for example {@code from './components/App.js'}. The group is
	 * the path. Vue has no dot at the start, because the import map finds it.
	 */
	private static final Pattern RELATIVE_IMPORT = Pattern.compile("from '(\\.[^']+)'");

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
	void test_hasNoDevUiOutsideDevMode() throws Exception {

		final var response = get(panel);

		assertThat(response.body()).contains("<meta name=\"ha-dev-ui-path\" content=\"\">");
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"main.js",
		"connection.js",
		"devices.js",
		"dev-ui.js",
		"components/App.js",
		"components/EntityValue.js",
		"vendor/vue.esm-browser.prod.js"
	})
	void test_servesModulesAsJavaScript(final String file) throws Exception {

		final var uri = panel.resolve(file);
		final var response = get(uri);

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.headers().firstValue("Content-Type"))
			.get(STRING)
			.contains("javascript");
	}

	@Test
	void test_servesStyles() throws Exception {

		final var uri = panel.resolve("panel.css");
		final var response = get(uri);

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).contains("--lumo-base-color");
	}

	@Test
	void test_servesEveryImportedModule() throws Exception {

		final var pending = new ArrayDeque<URI>();
		final var visited = new HashSet<URI>();

		pending.add(panel.resolve("main.js"));

		while (!pending.isEmpty()) {

			final var uri = pending.remove();
			final var isNew = visited.add(uri);

			if (!isNew) {
				continue;
			}

			final var response = get(uri);

			assertThat(response.statusCode())
				.as("Status of %s", uri)
				.isEqualTo(200);

			final var body = response.body();

			RELATIVE_IMPORT
				.matcher(body)
				.results()
				.map(match -> match.group(1))
				.map(uri::resolve)
				.forEach(pending::add);
		}

		assertThat(visited).contains(panel.resolve("components/App.js"));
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
