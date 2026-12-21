package com.github.sarxos.ha.deployment.devui;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.testdevice.TestGate;

import io.quarkus.test.QuarkusDevModeTest;


/**
 * The card in the Dev UI links to the service panel and to the Lovelace page. The panel knows the
 * address of the Dev UI, so it can take its theme and open a class in the IDE.
 */
class DevUiCardTest {

	/**
	 * Script with the cards of all extensions and their pages. The Dev UI reads it at start.
	 */
	private static final URI CARDS = URI.create("http://localhost:8080/q/dev-ui/devui-data.js");

	/**
	 * Page of the service panel.
	 */
	private static final URI PANEL = URI.create("http://localhost:8080/q/ha/");

	/**
	 * Lovelace page of the card.
	 */
	private static final URI LOVELACE = URI.create("http://localhost:8080/q/dev-ui/quarkus-home-assistant/qwc-ha-lovelace.js");

	@RegisterExtension
	static final QuarkusDevModeTest TEST = new QuarkusDevModeTest()
		.withApplicationRoot(root -> root.addClasses(TestGate.class));

	@Test
	void test_cardHasPanelAndLovelacePages() throws Exception {
		assertThat(get(CARDS))
			.contains("\"externalUrl\":\"/q/ha/\"")
			.contains("\"componentLink\":\"qwc-ha-lovelace.js\"");
	}

	@Test
	void test_servesLovelacePage() throws Exception {
		assertThat(get(LOVELACE)).contains("customElements.define('qwc-ha-lovelace'");
	}

	@Test
	void test_panelKnowsDevUi() throws Exception {
		assertThat(get(PANEL)).contains("<meta name=\"ha-dev-ui-path\" content=\"/q/dev-ui\">");
	}

	/**
	 * Gets a page that must exist.
	 */
	private static String get(final URI uri) throws Exception {
		try (final var client = HttpClient.newHttpClient()) {

			final var request = HttpRequest
				.newBuilder(uri)
				.build();

			final var response = client.send(request, BodyHandlers.ofString());

			assertThat(response.statusCode())
				.as("Status of %s", uri)
				.isEqualTo(200);

			return response.body();
		}
	}
}
