package com.github.sarxos.ha.deployment.devui;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;

import org.jboss.shrinkwrap.api.asset.StringAsset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.testdevice.TestGate;

import io.quarkus.test.QuarkusDevModeTest;


/**
 * An AI agent that connects to Dev MCP gets the methods of the extension as tools, without turning
 * them on one by one.
 */
class DevMcpTest {

	private static final String CONFIG = """
		quarkus.dev-mcp.enabled = true
		""";

	/**
	 * Address of the Dev MCP server.
	 */
	private static final URI DEV_MCP = URI.create("http://localhost:8080/q/dev-mcp");

	/**
	 * Request for the list of tools.
	 */
	private static final String LIST_TOOLS = """
		{"jsonrpc": "2.0", "id": 1, "method": "tools/list", "params": {}}
		""";

	@RegisterExtension
	static final QuarkusDevModeTest TEST = new QuarkusDevModeTest()
		.withApplicationRoot(root -> root
			.addClasses(TestGate.class)
			.addAsResource(new StringAsset(CONFIG), "application.properties"));

	@Test
	void test_givesToolsToAgents() throws Exception {
		try (final var client = HttpClient.newHttpClient()) {

			final var request = HttpRequest
				.newBuilder(DEV_MCP)
				.header("Content-Type", "application/json")
				.header("Accept", "application/json, text/event-stream")
				.POST(BodyPublishers.ofString(LIST_TOOLS))
				.build();

			final var response = client.send(request, BodyHandlers.ofString());

			assertThat(response.statusCode()).isEqualTo(200);
			assertThat(response.body()).contains(
				"quarkus-home-assistant_getDevices",
				"quarkus-home-assistant_getLovelaceCard",
				"quarkus-home-assistant_command");
		}
	}
}
