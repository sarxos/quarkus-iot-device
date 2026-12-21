package com.github.sarxos.ha.deployment.panel;

import static com.github.sarxos.ha.deployment.panel.PanelProdTest.NO_BROKER;
import static com.github.sarxos.ha.deployment.panel.PanelProdTest.PANEL;
import static com.github.sarxos.ha.deployment.panel.PanelTest.get;
import static org.assertj.core.api.Assertions.assertThat;

import org.jboss.shrinkwrap.api.asset.StringAsset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.quarkus.test.QuarkusProdModeTest;


/**
 * A production build has the service panel when {@code ha.panel.always-include} is true. Anonymous
 * users are allowed here, so the test needs no login; {@code WebSocketLoginProdTest} tests the login.
 */
class PanelAlwaysIncludeProdTest {

	private static final String CONFIG = """
		ha.panel.always-include = true
		ha.ws.allow-anonymous = true
		""";

	@RegisterExtension
	static final QuarkusProdModeTest TEST = new QuarkusProdModeTest()
		.withApplicationRoot(root -> root
			.addClasses(PanelTest.Lamp.class)
			.addAsResource(new StringAsset(CONFIG), "application.properties"))
		.setApplicationName("panel-always-include")
		.setApplicationVersion("1.0")
		.setRuntimeProperties(NO_BROKER)
		.setRun(true);

	@Test
	void test_hasPanel() throws Exception {

		final var response = get(PANEL);

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.body()).contains("ha-ws-path");
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "main.js", "components/App.js" })
	void test_browserChecksFileBeforeUse(final String file) throws Exception {

		final var uri = PANEL.resolve(file);
		final var response = get(uri);

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.headers().allValues("Cache-Control")).containsExactly("no-cache");
	}
}
