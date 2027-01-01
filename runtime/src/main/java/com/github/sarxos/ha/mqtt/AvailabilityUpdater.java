package com.github.sarxos.ha.mqtt;

import static io.vertx.core.buffer.Buffer.buffer;
import static jakarta.enterprise.event.Reception.IF_EXISTS;
import static java.lang.Integer.MIN_VALUE;
import static org.apache.commons.lang3.StringUtils.trim;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.apache.commons.lang3.Strings;
import org.eclipse.microprofile.config.Config;

import com.github.sarxos.ha.runtime.BrokerConnection;

import io.quarkus.logging.Log;
import io.quarkus.runtime.ShutdownEvent;
import io.smallrye.reactive.messaging.ClientCustomizer;
import io.smallrye.reactive.messaging.mqtt.MqttClientSessionCustomizer;
import io.smallrye.reactive.messaging.mqtt.session.MqttClientSession;
import io.smallrye.reactive.messaging.mqtt.session.MqttClientSessionOptions;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.BeforeDestroyed;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Updates the availability of the application and of its devices in Home Assistant. Home Assistant
 * shows an entity as available only when both are {@value #ONLINE_MSG}.
 * <p>
 * A device is {@value #OFFLINE_MSG} from the start of the application until it is ready, see
 * {@link #announceDevice}.
 * <p>
 * The availability of the application is a retained {@value #ONLINE_MSG} or {@value #OFFLINE_MSG}.
 * Home Assistant shows all entities of the application as unavailable when it is
 * {@value #OFFLINE_MSG}. Everything that sets the availability is in this class.
 * <p>
 * Who publishes {@value #OFFLINE_MSG} depends on how the application ends:
 * <ul>
 * <li>The broker, when the application is killed or loses the network. The application cannot
 * publish anything then, so the broker publishes the last will, see
 * {@link #configureLastWill}.</li>
 * <li>The application, when it stops normally. It disconnects from the broker, and the broker drops
 * the last will of a client that disconnects. Without {@value #OFFLINE_MSG} from the application,
 * Home Assistant would show the last values as if they were current.</li>
 * </ul>
 */
@Singleton
class AvailabilityUpdater
	implements ClientCustomizer<MqttClientSessionOptions>, MqttClientSessionCustomizer {

	/**
	 * The application works. Home Assistant uses the same word for its own status.
	 */
	static final String ONLINE_MSG = "online";

	/**
	 * The application does not work. Home Assistant uses the same word for its own status.
	 */
	static final String OFFLINE_MSG = "offline";

	/**
	 * Longest time the stop of the application waits for the broker to confirm
	 * {@value #OFFLINE_MSG}. A working broker confirms it in milliseconds. The limit is for a
	 * broker that does not answer, although the connection to it is still open.
	 */
	private static final Duration OFFLINE_TIMEOUT = Duration.ofSeconds(2);

	/**
	 * Publishes the messages. It is an {@link Instance}, because with a plain {@link MqttPublisher}
	 * the application does not start. The publisher needs the outgoing channel {@code ha-out}. To
	 * create this channel, the connector first needs this bean, because it customizes the MQTT
	 * client. At that time the channel does not exist yet, so the publisher cannot be created. The
	 * {@link Instance} creates it later, when the first message is published.
	 */
	@Inject
	Instance<MqttPublisher> publisher;

	@Inject
	BrokerConnection broker;

	@Inject
	Topics topics;

	/**
	 * MQTT sessions of the application. Usually there is one, but the application can have its own
	 * channels to another broker.
	 */
	private final List<MqttClientSession> sessions = new CopyOnWriteArrayList<>();

	/**
	 * Checks whether a message is {@value #ONLINE_MSG}. Home Assistant sends the same message
	 * about its own status. The case and the spaces around the word do not matter.
	 *
	 * @param payload the payload of the message
	 * @return True when the message says online
	 */
	static boolean isOnlineMessage(final String payload) {
		return Strings.CI.equals(trim(payload), ONLINE_MSG);
	}

	/**
	 * Adds the last will to the client options of the Home Assistant channels. The connector calls
	 * it for each MQTT channel. The application can have its own channels to another broker, and
	 * they must stay as they are.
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

		final var isHomeAssistantChannel = config
			.getOptionalValue("client-options-name", String.class)
			.filter(MqttClientOptionsProducer.NAME::equals)
			.isPresent();

		if (isHomeAssistantChannel) {
			configureLastWill(options);
		}

		return options;
	}

	/**
	 * Remembers a new MQTT session, to know later whether it is connected. A session stays the same
	 * after a reconnection.
	 *
	 * @param session the session, not connected yet
	 */
	@Override
	public void customize(final MqttClientSession session) {
		sessions.add(session);
	}

	/**
	 * Sets the last will, a retained {@value #OFFLINE_MSG} message. The broker publishes it when it
	 * loses the application without a normal disconnect.
	 *
	 * @param options the options of the MQTT client
	 */
	private void configureLastWill(final MqttClientSessionOptions options) {
		options.setWillTopic(topics.availability());
		options.setWillMessageBytes(buffer(OFFLINE_MSG));
		options.setWillQoS(MqttPublisher.QOS.value());
		options.setWillRetain(true);
	}

	/**
	 * Publishes {@value #ONLINE_MSG}, unless the application is already stopping. An announce or a
	 * heartbeat can still run on another thread when the application stops, and its
	 * {@value #ONLINE_MSG} must not replace the {@value #OFFLINE_MSG} on the broker. When the stop
	 * starts just after the check in this method, {@link PriorityMessageDecorator} drops the
	 * {@value #ONLINE_MSG}, so no lock is needed.
	 */
	void announceOnline() {
		if (!broker.isClosing()) {
			publisher
				.get()
				.publish(topics.availability(), ONLINE_MSG);
		}
	}

	/**
	 * Publishes whether a device is ready. The broker keeps the states of a device from before the
	 * restart. When the device cannot start, for example because its probe is broken, nothing
	 * replaces these states, and Home Assistant would show them as if they were current.
	 * <p>
	 * Nothing is published for the devices when the application stops, because the
	 * {@value #OFFLINE_MSG} of the application is enough then.
	 *
	 * @param deviceId device identifier
	 * @param isReady true when the device is ready
	 */
	void announceDevice(final String deviceId, final boolean isReady) {

		final var topic = topics.availability(deviceId);
		final var message = isReady ? ONLINE_MSG : OFFLINE_MSG;

		publisher
			.get()
			.publish(topic, message);
	}

	/**
	 * Publishes {@value #OFFLINE_MSG} when the application stops.
	 * <ul>
	 * <li>{@code @BeforeDestroyed(ApplicationScoped.class)} - CDI fires this event at the end of
	 * the stop, just before it destroys the beans. It comes after {@link ShutdownEvent}, also when
	 * an observer of {@link ShutdownEvent} throws. The application can use {@link ShutdownEvent} to
	 * change its last states, for example to turn a pump off, and they are published while the
	 * application is still online. The MQTT connection is open, because the connector closes it
	 * only after the beans are destroyed.</li>
	 * <li>{@code @Priority(MIN_VALUE)} - the lowest number is called first. Other observers of this
	 * event can close resources that are needed to send the message, for example thread pools. An
	 * observer that throws also stops CDI from calling the next ones.</li>
	 * <li>{@code IF_EXISTS} - CDI calls this method only when the bean already exists. The MQTT
	 * connector creates it together with the first channel, so without the bean there is no
	 * connection to publish on, for example when the start of the application failed early. By
	 * default CDI would create the bean only to call this method.</li>
	 * </ul>
	 * An exception is only logged, so the other observers of this event are always called.
	 *
	 * @param event the event, its content does not matter
	 */
	void onStop(
		@Observes(notifyObserver = IF_EXISTS)
		@Priority(MIN_VALUE)
		@BeforeDestroyed(ApplicationScoped.class) final Object event) {

		try {
			announceOffline();
		} catch (final RuntimeException e) {
			Log.errorf(e, """
				The application could not publish that it is offline. Home Assistant can show the last \
				values of the devices until the application starts again.""");
		}
	}

	/**
	 * Publishes {@value #OFFLINE_MSG} before the messages that wait to be sent, and waits until the
	 * broker confirms it. The connection to the broker is closed soon after this method, so without
	 * the wait it could be closed before the message is sent. Only the first call does it, the next
	 * ones do nothing. After this method {@link #announceOnline()} does nothing.
	 */
	private void announceOffline() {

		final var isFirstCall = broker.startClosing();

		if (!isFirstCall) {
			return;
		}

		// Without a connection the message cannot be sent, and waiting for it would only delay the
		// stop. It is not needed either. When the connection was lost, the broker has already
		// published the last will.

		if (!isConnected()) {
			Log.debugf("Not connected to the broker, so offline is not published");
			return;
		}

		final var topic = topics.availability();
		final var isDelivered = publisher
			.get()
			.publishFirstAndWait(topic, OFFLINE_MSG, OFFLINE_TIMEOUT);

		if (!isDelivered) {
			Log.warnf("""
				The broker did not confirm that the application is offline. Home Assistant can show \
				the last values of the devices until the application starts again.""");
		}
	}

	/**
	 * Checks whether the session of the Home Assistant channels is connected. It is the one that has
	 * a subscription to the status topic, in any state. The broker can leave the subscription without
	 * an answer, and messages are still delivered, so {@link BrokerConnection#isConnected()} is not
	 * enough here.
	 *
	 * @return True when messages can be sent
	 */
	private boolean isConnected() {

		final var statusTopic = topics.status();

		return sessions
			.stream()
			.filter(session -> session.getSubscriptionState(statusTopic) != null)
			.anyMatch(MqttClientSession::isConnected);
	}
}
