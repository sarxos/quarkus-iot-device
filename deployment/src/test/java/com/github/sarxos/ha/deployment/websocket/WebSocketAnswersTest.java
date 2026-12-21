package com.github.sarxos.ha.deployment.websocket;

import static com.github.sarxos.ha.deployment.testdevice.TestGauge.ID;
import static com.github.sarxos.ha.deployment.testdevice.TestGauge.LEVEL;
import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.net.URI;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.deployment.testdevice.TestGauge;
import com.github.sarxos.ha.runtime.BrokerConnection;
import com.github.sarxos.ha.runtime.DeviceRegistry;

import io.quarkus.test.QuarkusExtensionTest;
import io.quarkus.test.common.http.TestHTTPResource;
import io.quarkus.websockets.next.BasicWebSocketConnector;
import io.quarkus.websockets.next.OnTextMessage;
import io.quarkus.websockets.next.WebSocket;
import io.quarkus.websockets.next.WebSocketClientConnection;
import jakarta.inject.Inject;


/**
 * The endpoint answers every message of a browser, and the last change that a browser gets has the
 * current value. Changes do not go to other WebSocket endpoints of the application.
 */
class WebSocketAnswersTest {

	private static final String COMMAND = """
		{"device": "%s", "entity": "%s", "value": "%s"}""";

	private static final EntityAddress ADDRESS = new EntityAddress(ID, LEVEL);

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(TestGauge.class, Chat.class));

	/**
	 * An endpoint of the application, not of the extension.
	 */
	@WebSocket(path = "/chat")
	public static class Chat {

		/**
		 * Sends the text back.
		 */
		@OnTextMessage
		String onText(final String text) {
			return text;
		}
	}

	private final List<String> messages = new CopyOnWriteArrayList<>();

	@Inject
	DeviceRegistry registry;

	@Inject
	BrokerConnection broker;

	@TestHTTPResource("/")
	URI uri;

	private WebSocketClientConnection connection;

	@BeforeEach
	void connect() {

		// The test framework runs all tests on one instance.
		messages.clear();

		connection = open("/ws/device", messages);
		awaitMessage("\"type\":\"snapshot\"");
	}

	@AfterEach
	void disconnect() {
		connection.closeAndAwait();
	}

	@Test
	void test_answersPing() {

		connection.sendTextAndAwait("{\"type\": \"ping\"}");

		awaitMessage("{\"type\":\"pong\"}");
	}

	@Test
	void test_answersCommandThatChangesNothing() {

		registry.command(ADDRESS, "30", "test");

		connection.sendTextAndAwait(COMMAND.formatted(ID, LEVEL, "30"));

		awaitMessage("\"type\":\"accepted\"");
	}

	@Test
	void test_lastChangeHasCurrentValue() {

		for (var i = 0; i < 50; i++) {
			for (var level = 40; level <= 60; level++) {
				registry.command(ADDRESS, String.valueOf(level), "test");
			}
		}

		registry.command(ADDRESS, "77", "test");

		awaitMessage("\"value\":77.0");

		await()
			.during(ofSeconds(1))
			.atMost(ofSeconds(5))
			.untilAsserted(() -> assertThat(messages.getLast()).contains("\"value\":77.0"));
	}

	@Test
	void test_tellsAboutOverrideThatKeepsValue() {

		final var state = registry
			.findEntity(ADDRESS)
			.orElseThrow();

		registry.command(ADDRESS, "50", "test");
		awaitMessage("\"value\":50.0");

		state.overrideRaw(50.0, "test");
		awaitMessage("\"value\":50.0,\"overridden\":true");

		messages.clear();

		state.clearOverride("test");
		awaitMessage("\"value\":50.0,\"overridden\":false");
	}

	@Test
	void test_tellsAboutConnectionToBroker() {

		broker.update(true);
		awaitMessage("{\"type\":\"mqtt\",\"connected\":true}");

		final var received = new CopyOnWriteArrayList<String>();
		final var other = open("/ws/device", received);

		try {

			await()
				.atMost(ofSeconds(5))
				.untilAsserted(() -> assertThat(received)
					.first()
					.asString()
					.contains("\"mqtt_connected\":true"));

			// The same state again is not a change, so only one message has it.

			broker.update(true);
			broker.update(false);
			awaitMessage("{\"type\":\"mqtt\",\"connected\":false}");

			assertThat(messages)
				.filteredOn(message -> message.contains("\"type\":\"mqtt\""))
				.hasSize(2);

		} finally {
			broker.update(false);
			other.closeAndAwait();
		}
	}

	@Test
	void test_changesDoNotGoToOtherEndpoints() {

		final var chat = new CopyOnWriteArrayList<String>();
		final var other = open("/chat", chat);

		try {

			registry.command(ADDRESS, "88", "test");
			awaitMessage("\"value\":88.0");

			other.sendTextAndAwait("hello");

			await()
				.atMost(ofSeconds(5))
				.until(() -> !chat.isEmpty());

			assertThat(chat).containsExactly("hello");

		} finally {
			other.closeAndAwait();
		}
	}

	/**
	 * Opens a connection with its own connector, because a connector keeps only one message handler.
	 */
	private WebSocketClientConnection open(final String path, final List<String> received) {
		return BasicWebSocketConnector
			.create()
			.baseUri(uri)
			.path(path)
			.onTextMessage((_, message) -> received.add(message))
			.connectAndAwait();
	}

	private void awaitMessage(final String text) {
		await()
			.atMost(ofSeconds(5))
			.untilAsserted(() -> assertThat(messages).anySatisfy(message -> assertThat(message).contains(text)));
	}
}
