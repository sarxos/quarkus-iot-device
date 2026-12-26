package com.github.sarxos.ha.mqtt;

import static io.smallrye.reactive.messaging.mqtt.session.RequestedQoS.QOS_0;
import static io.smallrye.reactive.messaging.mqtt.session.SubscriptionState.SUBSCRIBED;
import static io.smallrye.reactive.messaging.mqtt.session.SubscriptionState.SUBSCRIBING;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import io.smallrye.reactive.messaging.mqtt.MqttClientSessionCustomizer;
import io.smallrye.reactive.messaging.mqtt.session.MqttClientSession;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Asks the broker to send the retained states and the retained discovery configs again, when the
 * application is ready to receive them.
 * <p>
 * The broker sends retained messages once, right after a subscription. The connector connects and
 * subscribes while it creates the channels, but the methods that receive the messages are connected
 * to the channels later. The connector drops every message that comes in between, without a trace in
 * the log. A native image starts so fast that the retained messages usually come in this gap. The
 * values set in Home Assistant were lost then, and the application published the initial values over
 * them.
 * <p>
 * An MQTT broker sends retained messages again for a new subscription, so {@link #requestAgain()}
 * unsubscribes and subscribes again. The first step is necessary, because the session ignores a
 * second subscription to the same topic. Nothing is lost between the two steps. Other messages on
 * these topics are publications of this application, or discovery configs of other applications,
 * and {@link MqttTransport} ignores both.
 * <p>
 * The connector has this fixed since December 2026, but only after its release 5.0.0. In the next
 * release a channel subscribes when its receiver is connected, so this class can be removed then.
 *
 * @see <a href="https://github.com/smallrye/smallrye-reactive-messaging/issues/3602">SmallRye
 *      issue 3602</a>
 */
@Singleton
class RetainedMessages implements MqttClientSessionCustomizer {

	/**
	 * All MQTT sessions of the application. The connector does not say which of them belongs to the
	 * Home Assistant channels, and the application can have its own MQTT channels.
	 */
	private final List<MqttClientSession> sessions = new CopyOnWriteArrayList<>();

	@Inject
	Topics topics;

	/**
	 * Remembers a new MQTT session.
	 *
	 * @param session the session, not connected yet
	 */
	@Override
	public void customize(final MqttClientSession session) {
		sessions.add(session);
	}

	/**
	 * Subscribes again to the retained states and to the retained discovery configs, so the broker
	 * sends them again. A message that was not lost the first time comes twice. Call it only when
	 * all channels are connected, for example from an observer of the startup event that runs after
	 * the messaging starts.
	 */
	void requestAgain() {
		for (final var session : sessions) {
			requestAgain(session, topics.states());
			requestAgain(session, topics.discoveries());
		}
	}

	private void requestAgain(final MqttClientSession session, final String topicFilter) {

		final var state = session.getSubscriptionState(topicFilter);
		final var isRequested = state == SUBSCRIBING || state == SUBSCRIBED;

		// There is no subscription when the session is not connected yet, or when it belongs to
		// other channels of the application. A session that connects later subscribes when the
		// channels are already connected, so it loses nothing.

		if (!isRequested) {
			return;
		}

		// The lowest QoS is enough. When the connection breaks before the messages come, the
		// session subscribes again after the reconnection, and the broker sends them again.

		session.unsubscribe(topicFilter);
		session.subscribe(topicFilter, QOS_0);
	}
}
