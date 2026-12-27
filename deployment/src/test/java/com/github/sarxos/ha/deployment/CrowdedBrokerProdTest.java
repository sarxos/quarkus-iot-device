package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.testdevice.TestBoiler.COMFORT;
import static com.github.sarxos.ha.deployment.testdevice.TestBoiler.ECO;
import static java.time.Duration.ofSeconds;
import static org.apache.commons.lang3.StringUtils.EMPTY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.testdevice.TestBoiler;
import com.github.sarxos.ha.deployment.testutils.TestBroker;

import io.quarkus.test.QuarkusProdModeTest;


/**
 * The broker keeps thousands of retained messages of other applications, for example the discovery
 * configs of zigbee2mqtt, and sends all of them to the application right after its start. The
 * connector keeps the messages that wait in a buffer. When the buffer is full, the channel ends
 * with an error and gets nothing more, so a message of this application that comes later is lost.
 * Other tests have the testing connector, which has no such buffer, so this one runs a production
 * application with the real connector.
 */
class CrowdedBrokerProdTest {

	/**
	 * Number of messages of other applications.
	 */
	private static final int CROWD = 2_000;

	private static final String APPLICATION = "crowded-broker-prod";
	private static final String COMFORT_STATE = "home/boiler/" + COMFORT + "/state";
	private static final String ECO_STATE = "home/boiler/" + ECO + "/state";
	private static final String ORPHAN_STATE = "home/boiler/old_probe/state";
	private static final String ORPHAN_CONFIG = "homeassistant/sensor/boiler/old_probe/config";

	/**
	 * Port of the broker. The application knows it from the start.
	 */
	private static final int PORT = TestBroker.freePort();

	/**
	 * Log of the application. The test extension gives the path of a log only to a test whose
	 * application it starts itself, so this test chooses the path.
	 */
	private static final Path LOG = Path
		.of("target", "crowded-broker-prod.log")
		.toAbsolutePath();

	@RegisterExtension
	static final QuarkusProdModeTest TEST = new QuarkusProdModeTest()
		.withApplicationRoot(root -> root
			.addClasses(TestBoiler.class))
		.setApplicationName(APPLICATION)
		.setApplicationVersion("1.0")
		.setRuntimeProperties(Map.of(
			"mp.messaging.connector.smallrye-mqtt.host", "127.0.0.1",
			"mp.messaging.connector.smallrye-mqtt.port", String.valueOf(PORT),
			"quarkus.log.file.enabled", "true",
			"quarkus.log.file.path", LOG.toString()));

	/**
	 * Removes the log of the previous test, because the application adds to an existing file.
	 *
	 * @throws IOException when the log cannot be removed
	 */
	@BeforeEach
	void removeLog() throws IOException {
		Files.deleteIfExists(LOG);
	}

	/**
	 * Stops the application, which the test starts itself, because the broker must run first.
	 */
	@AfterEach
	void stop() {
		TEST.stop();
	}

	@Test
	void test_removesOrphanThatComesAfterForeignConfigs() throws Exception {

		try (final var broker = TestBroker.start(PORT)) {

			retainForeignConfigs(broker);
			retainOrphan(broker);

			TEST.start();

			assertOrphanIsRemoved(broker);
			assertNoChannelFailed();
		}
	}

	@Test
	void test_removesOrphanThatComesBeforeForeignConfigs() throws Exception {

		try (final var broker = TestBroker.start(PORT)) {

			retainOrphan(broker);
			retainForeignConfigs(broker);

			TEST.start();

			assertOrphanIsRemoved(broker);
			assertNoChannelFailed();
		}
	}

	/**
	 * Other applications can use the same root topic, so their retained states come to this one too.
	 */
	@Test
	void test_restoresValuesThatComeAfterForeignStates() throws Exception {

		try (final var broker = TestBroker.start(PORT)) {

			retainForeignStates(broker);

			broker.retain(COMFORT_STATE, "24");
			broker.retain(ECO_STATE, "22");

			TEST.start();

			// The device publishes its values when it has restored them, or when the restore window
			// ends without them. In the second case these are the initial values.

			await()
				.atMost(ofSeconds(20))
				.untilAsserted(() -> {
					assertThat(broker.publishedTo(COMFORT_STATE)).isNotEmpty();
					assertThat(broker.publishedTo(ECO_STATE)).isNotEmpty();
				});

			assertThat(broker.publishedTo(COMFORT_STATE)).containsOnly("24");
			assertThat(broker.publishedTo(ECO_STATE)).containsOnly("22");
			assertNoChannelFailed();
		}
	}

	/**
	 * Retains the states of another application with the same root topic.
	 *
	 * @param broker the broker
	 */
	private static void retainForeignStates(final TestBroker broker) {
		for (var i = 0; i < CROWD; i++) {
			broker.retain("home/foreign/probe_%s/state".formatted(i), "1");
		}
	}

	/**
	 * Retains the discovery configs of another application.
	 *
	 * @param broker the broker
	 */
	private static void retainForeignConfigs(final TestBroker broker) {
		for (var i = 0; i < CROWD; i++) {

			final var topic = "homeassistant/sensor/foreign/probe_%s/config".formatted(i);
			final var state = "foreign/probe_%s".formatted(i);

			broker.retain(topic, config("foreign/availability", state));
		}
	}

	/**
	 * Retains the discovery config of an entity that is no longer in the code.
	 *
	 * @param broker the broker
	 */
	private static void retainOrphan(final TestBroker broker) {

		final var availability = "home/%s/availability".formatted(APPLICATION);

		broker.retain(ORPHAN_CONFIG, config(availability, ORPHAN_STATE));
	}

	private static String config(final String availability, final String state) {
		return """
			{"availability_topic": "%s", "state_topic": "%s"}""".formatted(availability, state);
	}

	/**
	 * Checks that the application removes the orphan, which happens when the restore window ends.
	 *
	 * @param broker the broker
	 */
	private static void assertOrphanIsRemoved(final TestBroker broker) {
		await()
			.atMost(ofSeconds(20))
			.untilAsserted(() -> assertThat(broker.publishedTo(ORPHAN_CONFIG))
				.containsExactly(EMPTY));
	}

	/**
	 * Checks that the buffer of no channel was full. The connector logs it as a broken connection to
	 * the broker.
	 *
	 * @throws IOException when the log cannot be read
	 */
	private static void assertNoChannelFailed() throws IOException {
		assertThat(Files.readString(LOG))
			.contains("Announced")
			.doesNotContain("BackPressureFailure", "SRMSG17105");
	}
}
