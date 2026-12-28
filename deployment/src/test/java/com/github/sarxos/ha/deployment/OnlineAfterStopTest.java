package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.testdevice.TestBoiler.COMFORT;
import static com.github.sarxos.ha.deployment.testdevice.TestBoiler.ID;
import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.lang.reflect.Proxy;

import org.eclipse.microprofile.reactive.messaging.spi.Connector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.testdevice.TestBoiler;
import com.github.sarxos.ha.mqtt.Topics;

import io.quarkus.test.QuarkusExtensionTest;
import io.smallrye.reactive.messaging.memory.TestingConnector;
import io.smallrye.reactive.messaging.mqtt.MqttClientSessionCustomizer;
import io.smallrye.reactive.messaging.mqtt.session.MqttClientSession;
import io.smallrye.reactive.messaging.mqtt.session.SubscriptionState;
import jakarta.enterprise.context.BeforeDestroyed;
import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.inject.spi.BeanManager;
import jakarta.inject.Inject;


/**
 * Home Assistant can come online while the application is stopping, and then all entities are
 * announced again on another thread. The announce must not publish {@code online} after the
 * {@code offline} of the stop, because {@code online} would stay on the broker. The test calls the
 * observer of the stop itself, so the application still runs and can receive the status.
 */
class OnlineAfterStopTest {

	private static final String STATUS_CHANNEL = "ha-status";

	private static final String UPDATER = "com.github.sarxos.ha.mqtt.AvailabilityUpdater";

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root
			.addClasses(TestBoiler.class, RetainedStates.class));

	@Inject
	@Connector(TestingConnector.CONNECTOR)
	TestingConnector mqtt;

	@Inject
	Topics topics;

	@Inject
	@Any
	Instance<MqttClientSessionCustomizer> customizers;

	@Inject
	BeanManager beans;

	@Test
	void test_staysOfflineWhenHomeAssistantComesOnline() {

		final var availability = topics.availability();

		// The testing connector has no connection, and without one offline is not published.

		connect();
		stop();

		assertThat(RetainedStates.publishedTo(mqtt, availability))
			.last()
			.isEqualTo("offline");

		final var statesAtStop = RetainedStates
			.published(mqtt, ID, COMFORT)
			.size();

		mqtt
			.<String> incoming(STATUS_CHANNEL)
			.deliver("online");

		// An announce publishes the states after the availability, so when the state is there, the
		// availability would be there too.

		await()
			.atMost(ofSeconds(5))
			.untilAsserted(() -> assertThat(RetainedStates.published(mqtt, ID, COMFORT))
				.hasSizeGreaterThan(statesAtStop));

		// The offline is published only once, also when the stop is announced again.

		stop();

		assertThat(RetainedStates.publishedTo(mqtt, availability))
			.containsOnlyOnce("offline")
			.last()
			.isEqualTo("offline");
	}

	/**
	 * Gives the application an MQTT session that is connected and subscribed.
	 */
	private void connect() {

		final var session = (MqttClientSession) Proxy.newProxyInstance(
			MqttClientSession.class.getClassLoader(),
			new Class<?>[] { MqttClientSession.class },
			(proxy, method, _) -> switch (method.getName()) {
				case "isConnected" -> true;
				case "getSubscriptionState" -> SubscriptionState.SUBSCRIBED;
				default -> method.getReturnType().isInstance(proxy) ? proxy : null;
			});

		customizers.forEach(customizer -> customizer.customize(session));
	}

	/**
	 * Tells only the availability updater that the application stops. With the real event Quarkus
	 * would close its thread pools too, and the status could not be received.
	 */
	private void stop() {

		final var event = new Object();

		beans
			.resolveObserverMethods(event, BeforeDestroyed.Literal.APPLICATION)
			.stream()
			.filter(observer -> UPDATER.equals(observer.getBeanClass().getName()))
			.forEach(observer -> observer.notify(event));
	}
}
