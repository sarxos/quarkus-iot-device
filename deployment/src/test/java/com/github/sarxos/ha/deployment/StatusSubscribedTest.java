package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.testdevice.TestBoiler.COMFORT;
import static com.github.sarxos.ha.deployment.testdevice.TestBoiler.ID;
import static io.smallrye.reactive.messaging.mqtt.session.SubscriptionState.FAILED;
import static io.smallrye.reactive.messaging.mqtt.session.SubscriptionState.SUBSCRIBED;
import static io.smallrye.reactive.messaging.mqtt.session.SubscriptionState.SUBSCRIBING;
import static io.smallrye.reactive.messaging.mqtt.session.SubscriptionState.UNSUBSCRIBED;
import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicReference;

import org.eclipse.microprofile.reactive.messaging.spi.Connector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.testdevice.TestBoiler;
import com.github.sarxos.ha.mqtt.Topics;
import com.github.sarxos.ha.runtime.BrokerConnection;

import io.quarkus.test.QuarkusExtensionTest;
import io.smallrye.reactive.messaging.memory.TestingConnector;
import io.smallrye.reactive.messaging.mqtt.MqttClientSessionCustomizer;
import io.smallrye.reactive.messaging.mqtt.session.MqttClientSession;
import io.smallrye.reactive.messaging.mqtt.session.SubscriptionEvent;
import io.smallrye.reactive.messaging.mqtt.session.SubscriptionState;
import io.smallrye.reactive.messaging.mqtt.session.impl.SubscriptionEventImpl;
import io.vertx.core.Handler;
import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;


/**
 * After a reconnection to the broker, the MQTT session subscribes to the Home Assistant status
 * again, and all entities are announced again, because the broker can have lost them. A
 * subscription to another topic, and a subscription that is not done yet, announce nothing. The
 * testing connector has no MQTT session, so the test gives the customizer a session that only
 * keeps the subscription state handler.
 */
class StatusSubscribedTest {

	private static final String SUBSCRIPTION_STATE_HANDLER = "subscriptionStateHandler";
	private static final String OTHER_TOPIC = "home/+/+/set";
	private static final int QOS = 1;

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root
			.addClasses(TestBoiler.class, RetainedStates.class));

	@Inject
	@Connector(TestingConnector.CONNECTOR)
	TestingConnector mqtt;

	@Inject
	@Any
	Instance<MqttClientSessionCustomizer> customizers;

	@Inject
	Topics topics;

	@Inject
	BrokerConnection broker;

	@Test
	void test_announcesAgainWhenStatusIsSubscribed() {

		final var handler = subscriptionStateHandler();
		final var status = topics.status();
		final var config = topics.discovery("number", ID, COMFORT);
		final var availability = topics.availability();
		final var configsAtStart = RetainedStates
			.publishedTo(mqtt, config)
			.size();
		final var availabilityAtStart = RetainedStates
			.publishedTo(mqtt, availability)
			.size();

		assertThat(configsAtStart).isPositive();

		// These do not announce. The subscription that comes last does, so if any of these had
		// announced, there would be two more configs and not one.

		handler.handle(event(OTHER_TOPIC, SUBSCRIBED));
		handler.handle(event(status, SUBSCRIBING));
		handler.handle(event(status, SUBSCRIBED));

		// The announce runs in another thread and publishes the availability after the configs, so
		// the availability can still be missing when the config is already there.

		awaitPublished(config, configsAtStart + 1);
		awaitPublished(availability, availabilityAtStart + 1);

		assertThat(RetainedStates.publishedTo(mqtt, availability))
			.last()
			.isEqualTo("online");
	}

	/**
	 * The connector resets the subscription after a lost connection, and makes it again after a
	 * reconnection. A refused subscription is also an answer of the broker. The other topic can
	 * belong to another broker, so it tells nothing.
	 */
	@Test
	void test_tracksConnectionToBroker() {

		final var handler = subscriptionStateHandler();
		final var status = topics.status();
		final var availability = topics.availability();
		final var availabilityAtStart = RetainedStates
			.publishedTo(mqtt, availability)
			.size();

		handler.handle(event(status, UNSUBSCRIBED));
		assertThat(broker.isConnected()).isFalse();

		handler.handle(event(OTHER_TOPIC, SUBSCRIBED));
		handler.handle(event(status, SUBSCRIBING));
		assertThat(broker.isConnected()).isFalse();

		handler.handle(event(status, SUBSCRIBED));
		assertThat(broker.isConnected()).isTrue();

		handler.handle(event(OTHER_TOPIC, UNSUBSCRIBED));
		assertThat(broker.isConnected()).isTrue();

		handler.handle(event(status, UNSUBSCRIBED));
		assertThat(broker.isConnected()).isFalse();

		handler.handle(event(status, FAILED));
		assertThat(broker.isConnected()).isTrue();

		// The subscription to the status above also announces all entities, in another thread. The
		// tests of this class share one application, so wait until the announce has published the
		// availability. Otherwise the other test could count these messages as its own.

		awaitPublished(availability, availabilityAtStart + 1);
	}

	/**
	 * Waits until the application has published the given number of messages to a topic, counted
	 * from its start.
	 *
	 * @param topic the topic
	 * @param count the expected number of messages
	 */
	private void awaitPublished(final String topic, final int count) {
		await()
			.atMost(ofSeconds(5))
			.untilAsserted(() -> assertThat(RetainedStates.publishedTo(mqtt, topic))
				.hasSize(count));
	}

	/**
	 * Gives every customizer a session, and returns the subscription state handler they set.
	 */
	@SuppressWarnings("unchecked")
	private Handler<SubscriptionEvent> subscriptionStateHandler() {

		final var handler = new AtomicReference<Handler<SubscriptionEvent>>();
		final var session = (MqttClientSession) Proxy.newProxyInstance(
			MqttClientSession.class.getClassLoader(),
			new Class<?>[] { MqttClientSession.class },
			(proxy, method, args) -> {

				if (SUBSCRIPTION_STATE_HANDLER.equals(method.getName())) {
					handler.set((Handler<SubscriptionEvent>) args[0]);
				}

				return method
					.getReturnType()
					.isInstance(proxy) ? proxy : null;
			});

		customizers.forEach(customizer -> customizer.customize(session));

		assertThat(handler.get()).isNotNull();

		return handler.get();
	}

	private static SubscriptionEvent event(final String topic, final SubscriptionState state) {
		return new SubscriptionEventImpl(topic, state, QOS);
	}
}
