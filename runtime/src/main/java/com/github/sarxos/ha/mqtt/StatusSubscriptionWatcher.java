package com.github.sarxos.ha.mqtt;

import static io.smallrye.reactive.messaging.mqtt.session.SubscriptionState.SUBSCRIBED;

import io.quarkus.logging.Log;
import io.smallrye.reactive.messaging.mqtt.MqttClientSessionCustomizer;
import io.smallrye.reactive.messaging.mqtt.session.MqttClientSession;
import io.smallrye.reactive.messaging.mqtt.session.SubscriptionEvent;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Tells when the application subscribed to the status topic of Home Assistant, with a
 * {@link StatusSubscribedEvent}. Subscription happens at start, and again after every reconnection
 * to the broker. When the status topic is subscribed, the transport announces all entities again,
 * see {@link MqttTransport}. It does not wait for retained values, because they come separately on
 * other topics.
 * <p>
 * Why announce again after a reconnection? While the application is disconnected from the broker,
 * Home Assistant can lose the entities of the application, or get stale states, and without this
 * watcher nothing would fix it until Home Assistant restarts:
 * <ul>
 * <li>The connector does not queue messages while it is disconnected. Every message the
 * application publishes in that time is dropped, so state changes from that time never reach Home
 * Assistant, and the last will {@code offline} stays on the availability topic.</li>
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
 * Limitation: the connector gives this customizer every MQTT session of the application, not only
 * the session of the Home Assistant channels. For the event this does not matter, because only a
 * session that subscribes to the Home Assistant status topic fires it. But a session holds only one
 * subscription state handler. If the application has its own customizer that sets this handler
 * too, the customizer that runs last wins, and the handler of the other one is never called.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
class StatusSubscriptionWatcher implements MqttClientSessionCustomizer {

	@Inject
	Topics topics;

	@Inject
	Event<StatusSubscribedEvent> subscribed;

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
	 * Fires the event when the status topic of Home Assistant is subscribed. Called on the Vert.x
	 * event loop, so the event is asynchronous, and announcing never blocks the loop.
	 *
	 * @param event the change of a subscription state
	 */
	private void onSubscriptionState(final SubscriptionEvent event) {

		final var isStatusTopic = topics
			.status()
			.equals(event.getTopic());
		final var isSubscribed = event.getSubscriptionState() == SUBSCRIBED;

		if (isStatusTopic && isSubscribed) {
			subscribed
				.fireAsync(new StatusSubscribedEvent())
				.exceptionally(this::onAnnounceFailed);
		}
	}

	private StatusSubscribedEvent onAnnounceFailed(final Throwable e) {

		Log.error("""
			Entities could not be announced to Home Assistant after the subscription to its \
			status. They come back when Home Assistant publishes online again.""", e);

		return null;
	}
}
