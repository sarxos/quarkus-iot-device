package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.testdevice.TestBoiler.COMFORT;
import static com.github.sarxos.ha.deployment.testdevice.TestBoiler.ECO;
import static io.smallrye.reactive.messaging.mqtt.session.RequestedQoS.QOS_0;
import static java.time.Duration.ofSeconds;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.apache.commons.lang3.StringUtils.EMPTY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.util.Map;
import java.util.concurrent.TimeoutException;

import org.eclipse.microprofile.config.Config;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.testdevice.TestBoiler;
import com.github.sarxos.ha.deployment.testutils.TestBroker;
import com.github.sarxos.ha.mqtt.Topics;

import io.quarkus.test.QuarkusProdModeTest;
import io.smallrye.reactive.messaging.ClientCustomizer;
import io.smallrye.reactive.messaging.mqtt.MqttClientSessionCustomizer;
import io.smallrye.reactive.messaging.mqtt.session.MqttClientSession;
import io.smallrye.reactive.messaging.mqtt.session.MqttClientSessionOptions;
import io.vertx.core.Future;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * The broker sends the retained messages before the channels of the application are connected. This
 * happens in a native image, which starts in a few hundredths of a second. The connector drops such
 * messages, so the application must ask for them again. Otherwise it publishes the initial values
 * over the values set in Home Assistant, and it does not remove the entities that are no longer in
 * the code. Other tests have the testing connector, which never drops a message, so this one runs a
 * production application with the real connector.
 */
class EarlyRetainedProdTest {

	private static final String APPLICATION = "early-retained-prod";
	private static final String COMFORT_STATE = "home/boiler/" + COMFORT + "/state";
	private static final String ECO_STATE = "home/boiler/" + ECO + "/state";
	private static final String ORPHAN_STATE = "home/boiler/old_probe/state";
	private static final String ORPHAN_CONFIG = "homeassistant/sensor/boiler/old_probe/config";

	/**
	 * Port of the broker. The application knows it from the start.
	 */
	private static final int PORT = TestBroker.freePort();

	@RegisterExtension
	static final QuarkusProdModeTest TEST = new QuarkusProdModeTest()
		.withApplicationRoot(root -> root
			.addClasses(TestBoiler.class, EarlySubscriber.class))
		.setApplicationName(APPLICATION)
		.setApplicationVersion("1.0")
		.setRuntimeProperties(Map.of(
			"mp.messaging.connector.smallrye-mqtt.host", "127.0.0.1",
			"mp.messaging.connector.smallrye-mqtt.port", String.valueOf(PORT)));

	/**
	 * Makes every start as fast as a native one, from the point of view of the connector. The
	 * connector asks for the client options before it creates each channel. When the first channel
	 * has created the MQTT session, this customizer subscribes to the topics of the application, and
	 * waits until the retained messages came. No channel has a receiver at this time, so the
	 * connector drops them. It subscribes to the same topics later, when it creates the other
	 * channels, but the session ignores it, because these subscriptions already exist.
	 */
	@Singleton
	static class EarlySubscriber
		implements MqttClientSessionCustomizer, ClientCustomizer<MqttClientSessionOptions> {

		/**
		 * Topic without messages, see {@link #subscribeEarly()}.
		 */
		private static final String LAST_TOPIC = "early/last";

		/**
		 * Seconds to wait for an answer of the broker.
		 */
		private static final long TIMEOUT = 10;

		/**
		 * Seconds that an observer of the subscription gets before the channels exist.
		 */
		private static final long PAUSE = 1;

		@Inject
		Topics topics;

		private MqttClientSession session;
		private boolean isDone;

		/**
		 * Remembers the MQTT session, which all channels share.
		 *
		 * @param session the session, not connected yet
		 */
		@Override
		public void customize(final MqttClientSession session) {
			this.session = session;
		}

		/**
		 * Subscribes early, when the connector creates the first channel after the session. Does not
		 * change the options.
		 *
		 * @param channel name of the channel
		 * @param config configuration of the channel
		 * @param options client options of the channel
		 * @return The same options
		 */
		@Override
		public MqttClientSessionOptions customize(
			final String channel,
			final Config config,
			final MqttClientSessionOptions options) {

			if (session != null && !isDone) {
				isDone = true;
				subscribeEarly();
			}

			return options;
		}

		private void subscribeEarly() {

			await(session.start());

			session.subscribe(topics.status(), QOS_0);
			session.subscribe(topics.states(), QOS_0);
			session.subscribe(topics.discoveries(), QOS_0);

			// The broker answers in order. When it confirms the last subscription, the retained
			// messages of the previous ones have already come.

			await(session.subscribe(LAST_TOPIC, QOS_0));

			// The subscription to the status calls an asynchronous observer, which could announce
			// too early. This start is slower than a native one, so give the observer some time
			// before the channels exist.

			pause();
		}

		private static void pause() {
			try {
				SECONDS.sleep(PAUSE);
			} catch (final InterruptedException e) {
				throw new IllegalStateException(e);
			}
		}

		private static void await(final Future<?> future) {
			try {
				future.await(TIMEOUT, SECONDS);
			} catch (final TimeoutException e) {
				throw new IllegalStateException("The broker does not answer", e);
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
	void test_restoresValuesThatCameBeforeChannels() throws Exception {

		try (final var broker = TestBroker.start(PORT)) {

			retainAll(broker);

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

			// The orphan is removed when the restore window ends.

			await()
				.atMost(ofSeconds(20))
				.untilAsserted(() -> assertThat(broker.publishedTo(ORPHAN_CONFIG))
					.containsExactly(EMPTY));
		}
	}

	/**
	 * The subscription to the Home Assistant status comes before the channels too. There is nothing
	 * to announce yet, so it must not end with an error in the log.
	 */
	@Test
	void test_startsWithoutErrors() throws Exception {

		try (final var broker = TestBroker.start(PORT)) {

			retainAll(broker);

			TEST.start();

			assertThat(TEST.getStartupConsoleOutput())
				.contains("Announced")
				.doesNotContain("ERROR");
		}
	}

	private static void retainAll(final TestBroker broker) {
		broker.retain(COMFORT_STATE, "24");
		broker.retain(ECO_STATE, "22");
		broker.retain(ORPHAN_CONFIG, """
			{
				"availability_topic": "home/%s/availability",
				"state_topic": "%s"
			}
			""".formatted(APPLICATION, ORPHAN_STATE));
	}
}
