package com.github.sarxos.ha.mqtt;

import static io.smallrye.reactive.messaging.mqtt.session.SubscriptionState.SUBSCRIBED;

import java.util.Objects;

import com.github.sarxos.ha.runtime.BrokerConnection;

import io.quarkus.logging.Log;
import io.smallrye.reactive.messaging.mqtt.MqttClientSessionCustomizer;
import io.smallrye.reactive.messaging.mqtt.session.MqttClientSession;
import io.smallrye.reactive.messaging.mqtt.session.SubscriptionEvent;
import io.smallrye.reactive.messaging.mqtt.session.SubscriptionState;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Reports each subscription to the status topic of Home Assistant with a
 * {@link StatusSubscribedEvent}. Subscription happens at start, and again after every reconnection
 * to the broker. When the status topic is subscribed, the transport announces all entities again,
 * see {@link MqttTransport}. It does not wait for retained values, because they come separately on
 * other topics.
 * <p>
 * Why announce again after a reconnection? While the application is disconnected from the broker,
 * Home Assistant can lose the entities of the application, or get stale states, and without this
 * watcher nothing would fix it until Home Assistant restarts:
 * <ul>
 * <li>The connector does not queue messages while it is disconnected. Every message the application
 * publishes in that time is dropped, so state changes from that time never reach Home Assistant,
 * and the last will {@value AvailabilityUpdater#OFFLINE_MSG} stays on the availability topic.</li>
 * <li>When the broker itself restarts and it has no persistence, it forgets all retained messages,
 * including the discovery configs. Home Assistant then has no entities of the application, and the
 * broker has nothing to give it.</li>
 * <li>Home Assistant would normally fix this itself. When it connects to the broker again, it
 * publishes {@code online} to its status topic, and the application announces again in
 * {@link MqttTransport#onHomeAssistantStatus}. But this message is not retained, and Home
 * Assistant can reconnect sooner than the application. If it publishes {@code online} before the
 * application has subscribed again, the application never receives it.</li>
 * </ul>
 * This is why the signal is the subscription to the status topic, and not the connection itself.
 * Once the application is subscribed, it cannot miss an {@code online} of Home Assistant any more.
 * Either the {@code online} came before the subscription, and the announce started here covers it,
 * or it comes after, and {@link MqttTransport#onHomeAssistantStatus} receives it.
 * <p>
 * The same subscription tells whether the application is connected to the broker, see
 * {@link BrokerConnection}. The connector resets it to not subscribed each time the connection is
 * lost. It is a better signal than the state of the session, because the session does not tell to
 * which broker it belongs, and the application can have its own MQTT channels to another broker.
 * <p>
 * Limitation: the connector gives this customizer every MQTT session of the application, not only
 * the session of the Home Assistant channels. For the event and for the connection this does not
 * matter, because only a session that subscribes to the Home Assistant status topic counts. But a
 * session holds only one subscription state handler. If the application has its own customizer
 * that sets this handler too, the customizer that runs last wins, and the handler of the other one
 * is never called.
 */
@Singleton
class StatusSubscriptionWatcher implements MqttClientSessionCustomizer {

	@Inject
	Topics topics;

	@Inject
	Event<StatusSubscribedEvent> subscribed;

	@Inject
	BrokerConnection broker;

	/**
	 * Sets the subscription state handler of a new MQTT session.
	 *
	 * @param session the session, not connected yet
	 */
	@Override
	public void customize(final MqttClientSession session) {
		session.subscriptionStateHandler(this::onSubscriptionState);
	}

	/**
	 * Updates the connection to the broker, and fires the event when the status topic of Home
	 * Assistant is subscribed. Called on the Vert.x event loop, so the event is asynchronous, and
	 * announcing never blocks the loop.
	 *
	 * @param event the change of a subscription state
	 */
	private void onSubscriptionState(final SubscriptionEvent event) {

		final var statusTopic = topics.status();
		final var eventTopic = event.getTopic();
		final var isStatusTopic = Objects.equals(statusTopic, eventTopic);

		if (!isStatusTopic) {
			return;
		}

		final var state = event.getSubscriptionState();

		updateBroker(state);

		if (state == SUBSCRIBED) {
			subscribed
				.fireAsync(new StatusSubscribedEvent())
				.exceptionally(this::onAnnounceFailed);
		}
	}

	/**
	 * Derives the connection to the broker from the state of the subscription. A refused
	 * subscription is an answer of the broker, for example when its access rules do not allow the
	 * topic, so the application is connected then too.
	 *
	 * @param state the state of the subscription to the status topic
	 */
	private void updateBroker(final SubscriptionState state) {
		switch (state) {
			case SUBSCRIBED, FAILED -> broker.update(true);
			case UNSUBSCRIBED -> broker.update(false);
			case SUBSCRIBING -> Log.debug("Connected to the broker, waiting for its answer to the subscription");
		}
	}

	private StatusSubscribedEvent onAnnounceFailed(final Throwable e) {

		Log.error("""
			Entities could not be announced to Home Assistant after the subscription to its \
			status. They come back when Home Assistant publishes online again.""", e);

		return null;
	}
}
