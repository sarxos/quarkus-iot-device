package com.github.sarxos.ha.deployment.panel;

import static com.github.sarxos.ha.deployment.panel.PanelTest.get;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.logging.LogRecord;

import org.jboss.shrinkwrap.api.asset.StringAsset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.panel.PanelTest.Lamp;

import io.quarkus.test.QuarkusExtensionTest;
import io.quarkus.test.common.http.TestHTTPResource;


/**
 * A non-application root path outside the HTTP root path cannot hold static resources. The build
 * then logs a warning, and the application starts without the panel.
 */
class PanelOutsideRootTest {

	private static final String CONFIG = """
		quarkus.http.root-path = /app
		quarkus.http.non-application-root-path = /q
		""";

	/**
	 * Logger of the panel build step. A name, not a class literal, because the test runs in another
	 * class loader than the package-private build step.
	 */
	private static final String PROCESSOR = "com.github.sarxos.ha.deployment.panel.PanelProcessor";

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root
			.addClasses(PanelTest.class, Lamp.class)
			.addAsResource(new StringAsset(CONFIG), "application.properties"))
		.setLogRecordPredicate(fromProcessor())
		.assertLogRecords(records -> assertThat(records)
			.anySatisfy(PanelOutsideRootTest::isOutsideRootWarning));

	@TestHTTPResource("/")
	URI server;

	@Test
	void test_startsWithoutPanel() throws Exception {

		final var outside = get(server.resolve("/q/ha/"));
		final var inside = get(server.resolve("/app/q/ha/"));

		assertThat(outside.statusCode()).isEqualTo(404);
		assertThat(inside.statusCode()).isEqualTo(404);
	}

	/**
	 * Matches log records of the panel build step.
	 *
	 * @return Predicate true for a record of {@link PanelProcessor}
	 */
	private static Predicate<LogRecord> fromProcessor() {
		return record -> PROCESSOR.equals(record.getLoggerName());
	}

	/**
	 * Checks that a record is the warning about the panel path outside the root path.
	 *
	 * @param record the log record
	 */
	private static void isOutsideRootWarning(final LogRecord record) {

		final var level = record.getLevel();
		final var message = record.getMessage();

		assertThat(level).isEqualTo(Level.WARNING);
		assertThat(message).contains("outside quarkus.http.root-path");
	}
}
