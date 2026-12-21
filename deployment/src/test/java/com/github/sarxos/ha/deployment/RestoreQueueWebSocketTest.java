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
 * A browser sends commands while the gauge restores its value. The browser learns that the commands
 * wait, and it gets the final answer to each of them when the gauge is ready.
 */
class RestoreQueueWebSocketTest {

	private static final String COMMAND = """
		{"device": "%s", "entity": "%s", "value": "42"}""".formatted(ID, LEVEL);

	private static final String OUT_OF_RANGE = """
		{"device": "%s", "entity": "%s", "value": "500"}""".formatted(ID, LEVEL);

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
	void test_answersCommandsThatWait() {

		final var messages = new CopyOnWriteArrayList<String>();
		final var connection = ws
			.baseUri(uri)
			.path("/ws/device")
			.onTextMessage((_, message) -> messages.add(message))
			.connectAndAwait();

		try {

			connection.sendTextAndAwait(COMMAND);

			awaitMessage(messages, "\"type\":\"queued\"");

			connection.sendTextAndAwait(OUT_OF_RANGE);

			await()
				.atMost(ofSeconds(5))
				.until(() -> countQueued(messages) == 2);

			RetainedStates.deliver(mqtt, ID, LEVEL, "15");

			awaitMessage(messages, "\"type\":\"accepted\"");
			awaitMessage(messages, "\"type\":\"rejected\"");
			awaitMessage(messages, "\"value\":42.0");

		} finally {
			connection.closeAndAwait();
		}
	}

	/**
	 * Counts the answers that say that a command waits.
	 */
	private static long countQueued(final CopyOnWriteArrayList<String> messages) {
		return messages
			.stream()
			.filter(message -> message.contains("\"type\":\"queued\""))
			.count();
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
