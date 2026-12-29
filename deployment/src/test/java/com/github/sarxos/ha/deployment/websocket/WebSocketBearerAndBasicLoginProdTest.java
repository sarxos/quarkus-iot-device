package com.github.sarxos.ha.deployment.websocket;

import static com.github.sarxos.ha.deployment.testutils.BuildLogs.fromWebSocketProcessor;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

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
 * With Basic login next to a bearer token a browser can log in, so the build logs no warning.
 */
class WebSocketBearerAndBasicLoginProdTest {

	/**
	 * Login with a bearer token.
	 */
	private static final Dependency JWT = Dependency.of("io.quarkus", "quarkus-smallrye-jwt", Version.getVersion());

	private static final String CONFIG = """
		quarkus.iot-device.panel.always-include = true
		quarkus.http.auth.basic = true
		""";

	@RegisterExtension
	static final QuarkusProdModeTest TEST = new QuarkusProdModeTest()
		.withApplicationRoot(root -> root
			.addClasses(TestGate.class)
			.addAsResource(new StringAsset(CONFIG), "application.properties"))
		.setApplicationName("web-socket-bearer-and-basic-login-prod")
		.setApplicationVersion("1.0")
		.setForcedDependencies(List.of(JWT))
		.setLogRecordPredicate(fromWebSocketProcessor());

	/**
	 * Result of the build with its log.
	 */
	@ProdBuildResults
	ProdModeTestResults results;

	@Test
	void test_buildDoesNotWarn() {

		final var records = results.getRetainedBuildLogRecords();

		assertThat(records).isEmpty();
	}
}
