package com.github.sarxos.ha.deployment;

import static java.time.Duration.ofMillis;
import static java.time.Duration.ofSeconds;
import static java.util.concurrent.TimeUnit.MILLISECONDS;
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
 * The network to the broker is slow, and the application changes its states faster than the broker
 * confirms them. The states wait in a queue, and it gets longer all the time. The
 * {@code offline} must not wait behind them when the application stops, because the time for it is
 * short.
 */
class SlowBrokerStopProdTest {

	private static final String AVAILABILITY = "home/slow-broker-stop-prod/availability";

	private static final String COUNT_STATE = "home/counter/count/state";

	/**
	 * Port of the broker. The application knows it from the start.
	 */
	private static final int PORT = TestBroker.freePort();

	@RegisterExtension
	static final QuarkusProdModeTest TEST = new QuarkusProdModeTest()
		.withApplicationRoot(root -> root
			.addClasses(Counter.class, CounterDriver.class))
		.setApplicationName("slow-broker-stop-prod")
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
	 * Counts on its own thread, a few times faster than the broker confirms the messages.
	 */
	@Singleton
	static class CounterDriver {

		/**
		 * The last number. All messages fit in the buffer of the channel, which is for 1024.
		 */
		private static final int MESSAGES = 600;

		/**
		 * Time between two messages.
		 */
		private static final long PAUSE_NANOS = MILLISECONDS.toNanos(2);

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
	 * Stops the application also when the test fails before it does it.
	 */
	@AfterEach
	void stop() {
		TEST.stop();
	}

	@Test
	void test_publishesOfflineBeforeTheQueuedStates() throws Exception {
		try (final var broker = TestBroker.start(PORT)) {

			broker.delayConfirmations(ofMillis(20));
			TEST.start();

			await()
				.atMost(ofSeconds(20))
				.untilAsserted(() -> {

					// The second announce is after the subscription to the Home Assistant status. The
					// queue is long by then, so a message that does not go first would be too late.

					assertThat(broker.publishedTo(AVAILABILITY)).hasSize(2);
					assertThat(broker.publishedTo(COUNT_STATE)).hasSizeGreaterThan(20);
				});

			TEST.stop();

			assertThat(broker.publishedTo(AVAILABILITY))
				.last()
				.isEqualTo("offline");
		}
	}
}
