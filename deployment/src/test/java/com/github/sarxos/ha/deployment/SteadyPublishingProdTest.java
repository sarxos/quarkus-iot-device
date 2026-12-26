package com.github.sarxos.ha.deployment;

import static java.time.Duration.ofSeconds;
import static java.util.concurrent.TimeUnit.MICROSECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.util.Map;
import java.util.concurrent.locks.LockSupport;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.deployment.testutils.TestBroker;

import io.quarkus.runtime.Startup;
import io.quarkus.test.QuarkusProdModeTest;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * The application publishes for a long time, one message after another, and every message comes
 * from a thread that is not the thread of the MQTT connection. The broker is on the same
 * computer, so it confirms a message almost at once. When the connector gets the confirmation
 * before it remembers the message, it waits for the confirmation forever, and nothing is
 * published any more. This happens once in many messages, so the test sends thousands of them.
 * Other tests have the testing connector, which confirms nothing, so this one runs a production
 * application with the real connector.
 */
class SteadyPublishingProdTest {

	/**
	 * Number of messages. Without the fix the application stops long before the last one.
	 */
	private static final int MESSAGES = 20_000;

	private static final String COUNT_STATE = "home/counter/count/state";

	/**
	 * Port of the broker. The application knows it from the start.
	 */
	private static final int PORT = TestBroker.freePort();

	@RegisterExtension
	static final QuarkusProdModeTest TEST = new QuarkusProdModeTest()
		.withApplicationRoot(root -> root
			.addClasses(Counter.class, CounterDriver.class))
		.setApplicationName("steady-publishing-prod")
		.setApplicationVersion("1.0")
		.setRuntimeProperties(Map.of(
			"mp.messaging.connector.smallrye-mqtt.host", "127.0.0.1",
			"mp.messaging.connector.smallrye-mqtt.port", String.valueOf(PORT)));

	/**
	 * A device with one number that only goes up.
	 */
	@HaDevice(
		id = "counter",
		name = "Counter")
	public static class Counter {

		/**
		 * Number of the last message.
		 */
		@Sensor(name = "Count")
		State<Integer> count;
	}

	/**
	 * Counts from one to {@link #MESSAGES} on its own thread, slowly enough for the broker to
	 * confirm most of the messages before the next one. Then each message is sent by this thread,
	 * and not by the thread of the connection, which sends the messages that wait in the queue.
	 */
	@Singleton
	static class CounterDriver {

		/**
		 * Time between two messages.
		 */
		private static final long PAUSE_NANOS = MICROSECONDS.toNanos(200);

		@Inject
		Counter counter;

		/**
		 * Starts to count when the application starts.
		 */
		@Startup
		void start() {
			Thread
				.ofPlatform()
				.daemon()
				.start(this::count);
		}

		private void count() {
			for (var i = 1; i <= MESSAGES; i++) {
				counter.count.set(i);
				LockSupport.parkNanos(PAUSE_NANOS);
			}
		}
	}

	/**
	 * Stops the application, which the test starts itself, because the broker must run first.
	 */
	@AfterEach
	void stop() {
		TEST.stop();
	}

	@Test
	void test_publishesUntilTheLastMessage() throws Exception {

		final var last = String.valueOf(MESSAGES);

		try (final var broker = TestBroker.start(PORT)) {

			TEST.start();

			await()
				.atMost(ofSeconds(30))
				.untilAsserted(() -> assertThat(broker.publishedTo(COUNT_STATE))
					.last()
					.isEqualTo(last));
		}
	}
}
