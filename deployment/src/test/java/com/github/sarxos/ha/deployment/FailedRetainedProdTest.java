package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.testdevice.TestBoiler.COMFORT;
import static com.github.sarxos.ha.deployment.testdevice.TestBoiler.ECO;
import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.deployment.testdevice.TestBoiler;
import com.github.sarxos.ha.deployment.testutils.TestBroker;
import com.github.sarxos.ha.mqtt.Topics;

import io.quarkus.test.QuarkusProdModeTest;
import jakarta.annotation.Priority;
import jakarta.enterprise.inject.Alternative;
import jakarta.inject.Singleton;


/**
 * One retained message fails, and the values that come after it are still restored. In dev mode a
 * live reload can interrupt the message that is just being processed. When such a failure stopped
 * the channel, the application published the initial values over the values set in Home Assistant.
 * The failure strategy belongs to the real connector, so this test runs a production application.
 */
class FailedRetainedProdTest {

	private static final String BROKEN_STATE = "home/boiler/broken/state";
	private static final String COMFORT_STATE = "home/boiler/" + COMFORT + "/state";
	private static final String ECO_STATE = "home/boiler/" + ECO + "/state";

	/**
	 * Port of the broker. The application knows it from the start.
	 */
	private static final int PORT = TestBroker.freePort();

	@RegisterExtension
	static final QuarkusProdModeTest TEST = new QuarkusProdModeTest()
		.withApplicationRoot(root -> root
			.addClasses(TestBoiler.class, FailingTopics.class))
		.setApplicationName("failed-retained-prod")
		.setApplicationVersion("1.0")
		.setRuntimeProperties(Map.of(
			"mp.messaging.connector.smallrye-mqtt.host", "127.0.0.1",
			"mp.messaging.connector.smallrye-mqtt.port", String.valueOf(PORT)));

	/**
	 * Fails on the topic of one message, and works normally for others.
	 */
	@Singleton
	@Alternative
	@Priority(1)
	static class FailingTopics extends Topics {

		@Override
		public Optional<EntityAddress> parse(final String topic, final String suffix) {

			if (topic.equals(BROKEN_STATE)) {
				throw new IllegalStateException("This message fails on purpose");
			}

			return super.parse(topic, suffix);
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
	void test_restoresValuesAfterFailedMessage() throws Exception {

		try (final var broker = TestBroker.start(PORT)) {

			// The broker sends the messages in this order, so the failure comes first.

			broker.retain(BROKEN_STATE, "1");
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
		}
	}
}
