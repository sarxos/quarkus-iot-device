package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.testdevice.TestGauge.ID;
import static com.github.sarxos.ha.deployment.testdevice.TestGauge.LEVEL;
import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.net.URI;
import java.util.concurrent.CopyOnWriteArrayList;

import org.eclipse.microprofile.reactive.messaging.spi.Connector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.testdevice.TestGauge;

import io.quarkus.test.QuarkusExtensionTest;
import io.quarkus.test.common.http.TestHTTPResource;
import io.quarkus.websockets.next.BasicWebSocketConnector;
import io.smallrye.reactive.messaging.memory.TestingConnector;
import jakarta.inject.Inject;


/**
 * A browser sends a command while the gauge restores its value. The browser learns why the command is
 * rejected, and the same command works when the gauge is ready.
 */
class RestoreWebSocketTest {

	private static final String COMMAND = """
		{"device": "%s", "entity": "%s", "value": "42"}""".formatted(ID, LEVEL);

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root
			.addClasses(TestGauge.class, RetainedStates.class)
			.addAsResource(RetainedStates.RESTORE_CONFIG, RetainedStates.CONFIG_RESOURCE));

	@Inject
	@Connector(TestingConnector.CONNECTOR)
	TestingConnector mqtt;

	@Inject
	BasicWebSocketConnector ws;

	@TestHTTPResource("/")
	URI uri;

	@Test
	void test_rejectsCommandUntilValueComes() {

		final var messages = new CopyOnWriteArrayList<String>();
		final var connection = ws
			.baseUri(uri)
			.path("/ws/device")
			.onTextMessage((_, message) -> messages.add(message))
			.connectAndAwait();

		try {

			connection.sendTextAndAwait(COMMAND);

			awaitMessage(messages, "\"type\":\"rejected\"");
			awaitMessage(messages, "The device is initializing");

			RetainedStates.deliver(mqtt, ID, LEVEL, "15");

			awaitMessage(messages, "\"value\":15.0");

			connection.sendTextAndAwait(COMMAND);

			awaitMessage(messages, "\"type\":\"accepted\"");
			awaitMessage(messages, "\"value\":42.0");

		} finally {
			connection.closeAndAwait();
		}
	}

	/**
	 * Waits until the browser gets a message about the level with the given text.
	 */
	private static void awaitMessage(final CopyOnWriteArrayList<String> messages, final String text) {
		await()
			.atMost(ofSeconds(5))
			.untilAsserted(() -> assertThat(messages)
				.anySatisfy(message -> assertThat(message)
					.contains("\"entity\":\"level\"")
					.contains(text)));
	}
}
