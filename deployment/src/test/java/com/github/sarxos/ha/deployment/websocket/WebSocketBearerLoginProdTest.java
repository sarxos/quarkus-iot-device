package com.github.sarxos.ha.deployment.websocket;

import static com.github.sarxos.ha.deployment.testutils.BuildLogs.fromWebSocketProcessor;
import static java.util.logging.Level.WARNING;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.logging.LogRecord;

import org.jboss.shrinkwrap.api.asset.StringAsset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.testdevice.TestGate;

import io.quarkus.builder.Version;
import io.quarkus.maven.dependency.Dependency;
import io.quarkus.test.ProdBuildResults;
import io.quarkus.test.ProdModeTestResults;
import io.quarkus.test.QuarkusProdModeTest;


/**
 * A browser does not send a bearer token to the device endpoint. A production build with the service
 * panel and with a bearer token as the only login passes, but logs a warning. The setting that lets
 * a page send the token as a subprotocol does not help, because the panel does not use it.
 */
class WebSocketBearerLoginProdTest {

	/**
	 * Login with a bearer token.
	 */
	private static final Dependency JWT = Dependency.of("io.quarkus", "quarkus-smallrye-jwt", Version.getVersion());

	private static final String CONFIG = """
		quarkus.iot-device.panel.always-include = true
		quarkus.websockets-next.server.propagate-subprotocol-headers = true
		""";

	@RegisterExtension
	static final QuarkusProdModeTest TEST = new QuarkusProdModeTest()
		.withApplicationRoot(root -> root
			.addClasses(TestGate.class)
			.addAsResource(new StringAsset(CONFIG), "application.properties"))
		.setApplicationName("web-socket-bearer-login-prod")
		.setApplicationVersion("1.0")
		.setForcedDependencies(List.of(JWT))
		.setLogRecordPredicate(fromWebSocketProcessor());

	/**
	 * Result of the build with its log.
	 */
	@ProdBuildResults
	ProdModeTestResults results;

	@Test
	void test_buildWarnsThatBrowserCannotLogIn() {

		final var records = results.getRetainedBuildLogRecords();

		assertThat(records)
			.singleElement()
			.satisfies(WebSocketBearerLoginProdTest::isBearerTokenWarning);
	}

	/**
	 * Checks that a record is the warning about a bearer token as the only login, and that it names
	 * logins that work in a browser.
	 *
	 * @param record the log record
	 */
	private static void isBearerTokenWarning(final LogRecord record) {

		final var level = record.getLevel();
		final var message = record.getMessage();

		assertThat(level).isEqualTo(WARNING);
		assertThat(message)
			.contains("quarkus-smallrye-jwt")
			.contains("quarkus.http.auth.basic=true")
			.contains("quarkus.oidc.application-type=web-app");
	}
}
