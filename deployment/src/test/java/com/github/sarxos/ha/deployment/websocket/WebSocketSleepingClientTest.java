package com.github.sarxos.ha.deployment.websocket;

import static com.github.sarxos.ha.deployment.testutils.WebSocketClient.connect;
import static com.github.sarxos.ha.ws.DeviceWebSocket.ENDPOINT_ID;
import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.testdevice.TestNote;
import com.github.sarxos.ha.deployment.testutils.WebSocketClient;

import io.quarkus.test.QuarkusExtensionTest;
import io.quarkus.websockets.next.OpenConnections;
import jakarta.inject.Inject;


/**
 * A phone puts a page to sleep. The connection stays open, but nobody reads from it. The endpoint
 * stops sending to such a client, so its messages do not fill the memory. The client is
 * disconnected when it wakes up.
 */
class WebSocketSleepingClientTest {

	/**
	 * Length of a text that needs few messages to fill the buffers of the network.
	 */
	private static final int LENGTH = 100_000;

	/**
	 * Number of texts that is more than the buffers of the network can take.
	 */
	private static final int COUNT = 500;

	/**
	 * Milliseconds to wait for the next part of the messages.
	 */
	private static final int READ_TIMEOUT = 30_000;

	/**
	 * Text of the last message. A client that was abandoned must not get it.
	 */
	private static final String LATE = "late text";

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(TestNote.class, WebSocketClient.class))
		.overrideRuntimeConfigKey("quarkus.websockets-next.server.per-message-compression-supported", "false");

	@Inject
	TestNote note;

	@Inject
	OpenConnections connections;

	@Test
	void test_abandonsClientThatStopsReading() throws Exception {
		try (final var sleeping = connect()) {

			await()
				.atMost(ofSeconds(5))
				.until(() -> countConnections() == 1);

			// The endpoint sends only the current text, so a short break lets every text go out.

			for (var i = 0; i < COUNT; i++) {
				note.write("%d %s".formatted(i, "x".repeat(LENGTH)));
				Thread.sleep(2);
			}

			// The endpoint waits 10 seconds for a client that does not take a message. Nothing
			// outside the endpoint shows that it stopped to wait, so the test waits a bit longer.

			Thread.sleep(ofSeconds(12));

			note.write(LATE);

			// The client wakes up. It reads the old messages up to the end of the connection.

			sleeping.setSoTimeout(READ_TIMEOUT);

			final var bytes = sleeping
				.getInputStream()
				.readAllBytes();

			final var messages = new String(bytes, StandardCharsets.UTF_8);

			assertThat(messages).contains("snapshot");
			assertThat(messages).doesNotContain(LATE);

			await()
				.atMost(ofSeconds(5))
				.until(() -> countConnections() == 0);
		}
	}

	private int countConnections() {
		return connections
			.findByEndpointId(ENDPOINT_ID)
			.size();
	}
}
