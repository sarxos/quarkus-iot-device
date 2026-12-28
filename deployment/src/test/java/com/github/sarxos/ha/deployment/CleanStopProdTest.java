package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.testdevice.TestBoiler.COMFORT;
import static com.github.sarxos.ha.deployment.testdevice.TestBoiler.ID;
import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.testdevice.TestBoiler;
import com.github.sarxos.ha.deployment.testutils.TestBroker;

import io.quarkus.test.QuarkusProdModeTest;


/**
 * The application stops normally, as after SIGTERM. It disconnects from the broker, so the broker
 * drops the last will, and the application must publish {@code offline} itself. Otherwise Home
 * Assistant shows the last values of the devices as if they were current. Other tests have the
 * testing connector, which has no connection to close, so this one runs a production application
 * with the real connector.
 */
class CleanStopProdTest {

	private static final String AVAILABILITY = "home/clean-stop-prod/availability";
	private static final String COMFORT_STATE = String.join("/", "home", ID, COMFORT, "state");

	/**
	 * Port of the broker. The application knows it from the start.
	 */
	private static final int PORT = TestBroker.freePort();

	/**
	 * Log of the application, readable also after the stop.
	 */
	private static final Path LOG = temporaryFile();

	@RegisterExtension
	static final QuarkusProdModeTest TEST = new QuarkusProdModeTest()
		.withApplicationRoot(root -> root
			.addClasses(TestBoiler.class))
		.setApplicationName("clean-stop-prod")
		.setApplicationVersion("1.0")
		.setRuntimeProperties(Map.of(
			"mp.messaging.connector.smallrye-mqtt.host", "127.0.0.1",
			"mp.messaging.connector.smallrye-mqtt.port", String.valueOf(PORT),
			"quarkus.log.file.enabled", "true",
			"quarkus.log.file.path", LOG.toString()));

	/**
	 * Stops the application also when the test fails before it does it.
	 */
	@AfterEach
	void stop() {
		TEST.stop();
	}

	@Test
	void test_publishesOfflineWhenItStops() throws Exception {
		try (final var broker = TestBroker.start(PORT)) {

			TEST.start();

			// The state of a number is published when the restore window is over, so at this time
			// the application is fully started and connected.

			await()
				.atMost(ofSeconds(20))
				.untilAsserted(() -> assertThat(broker.publishedTo(COMFORT_STATE)).isNotEmpty());

			assertThat(broker.publishedTo(AVAILABILITY))
				.isNotEmpty()
				.containsOnly("online");

			TEST.stop();

			assertThat(broker.publishedTo(AVAILABILITY))
				.last()
				.isEqualTo("offline");
		}
	}

	/**
	 * The application publishes {@code online} as soon as it is connected. It must publish
	 * {@code offline} too when it stops before the broker answers its subscriptions.
	 */
	@Test
	void test_publishesOfflineWhenSubscriptionsHaveNoAnswer() throws Exception {
		try (final var broker = TestBroker.start(PORT)) {

			broker.ignoreSubscriptions();
			TEST.start();

			await()
				.atMost(ofSeconds(20))
				.untilAsserted(() -> assertThat(broker.publishedTo(AVAILABILITY)).contains("online"));

			TEST.stop();

			assertThat(broker.publishedTo(AVAILABILITY))
				.last()
				.isEqualTo("offline");
		}
	}

	/**
	 * A killed application cannot publish anything, so the broker must know the last will from the
	 * start.
	 */
	@Test
	void test_givesLastWillToTheBroker() throws Exception {
		try (final var broker = TestBroker.start(PORT)) {

			TEST.start();

			await()
				.atMost(ofSeconds(20))
				.untilAsserted(() -> assertThat(broker.lastWillsOf(AVAILABILITY)).containsExactly("offline"));
		}
	}

	/**
	 * The connection to the broker is closed at the very end of the stop, when there are no beans
	 * any more. The end of the connection must not reach the beans then, because it fails, and the
	 * log shows an error after each normal stop.
	 */
	@Test
	void test_logsNoErrorWhenItStops() throws Exception {
		try (final var broker = TestBroker.start(PORT)) {

			TEST.start();

			await()
				.atMost(ofSeconds(20))
				.untilAsserted(() -> assertThat(broker.publishedTo(COMFORT_STATE)).isNotEmpty());

			TEST.stop();

			assertThat(Files.readString(LOG))
				.contains("clean-stop-prod stopped in")
				.doesNotContain("ERROR");
		}
	}

	/**
	 * Creates the file for the log. The application is configured before the test starts, so the
	 * temporary directory of JUnit would come too late.
	 */
	private static Path temporaryFile() {
		try {

			final var path = Files.createTempFile("clean-stop-prod", ".log");

			path
				.toFile()
				.deleteOnExit();

			return path;
		} catch (final IOException e) {
			throw new UncheckedIOException("The log file cannot be created", e);
		}
	}
}
