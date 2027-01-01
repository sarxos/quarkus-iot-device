package com.github.sarxos.ha.mqtt;

import static org.apache.commons.lang3.StringUtils.EMPTY;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

import org.eclipse.microprofile.config.Config;
import org.eclipse.microprofile.reactive.messaging.Message;

import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.operators.multi.processors.UnicastProcessor;
import io.smallrye.reactive.messaging.SubscriberDecorator;
import io.smallrye.reactive.messaging.mqtt.SendingMqttMessageMetadata;
import jakarta.inject.Singleton;


/**
 * Sends priority messages before the messages that wait in the {@code ha-out} channel.
 * <p>
 * The connector sends one message at a time, and waits until the broker confirms it. When the
 * network is slow, or there are many entities, hundreds of messages can wait in the channel. When
 * the application stops, there is no time to wait for all of them, and a priority message (e.g.
 * offline announcement) must be sent before the connection is closed. A priority message waits only
 * for the few messages that the channel has already given to the connector.
 * <p>
 * A priority message is the last one on its topic. The messages to the same topic that still wait
 * are older, so they are dropped, for example an {@value AvailabilityUpdater#ONLINE_MSG} from the
 * last heartbeat. If it was sent after {@value AvailabilityUpdater#OFFLINE_MSG}, it would replace
 * it on the broker. The messages to other topics are not dropped, they are sent after the priority
 * one as long as the connection is open.
 */
@Singleton
class PriorityMessageDecorator implements SubscriberDecorator {

	private static final String CHANNEL = "ha-out";

	/**
	 * Before {@link ConnectionThreadDecorator}, which must be the last one, because it moves all
	 * messages to the thread of the connection.
	 */
	private static final int DECORATOR_PRIORITY = DEFAULT_PRIORITY - 1;

	/**
	 * Messages taken in advance from each of the two sources. When it is larger, a priority message
	 * waits longer.
	 */
	private static final int PREFETCH = 1;

	/**
	 * Priority messages that are not sent yet.
	 */
	private final Queue<Message<?>> priorityMessages = new ConcurrentLinkedQueue<>();

	/**
	 * Gives a signal for each priority message. It wakes up the channel when no ordinary message
	 * waits in it.
	 */
	private final UnicastProcessor<Optional<Message<?>>> signals = UnicastProcessor.create();

	/**
	 * Topics of the priority messages. Other messages to these topics are not sent any more.
	 */
	private final Set<String> priorityTopics = ConcurrentHashMap.newKeySet();

	/**
	 * Sends a message before the messages that wait in the channel. After it, only priority
	 * messages can be sent to the same topic.
	 *
	 * @param topic the topic of the message
	 * @param message the message
	 */
	void send(final String topic, final Message<?> message) {
		priorityTopics.add(topic);
		priorityMessages.add(message);
		signals.onNext(Optional.empty());
	}

	@Override
	public int getPriority() {
		return DECORATOR_PRIORITY;
	}

	/**
	 * Adds the priority messages to the {@code ha-out} channel. Other channels belong to the
	 * application and stay as they are.
	 *
	 * @param messages the messages on the way to the connector
	 * @param channels names of the channel
	 * @param config configuration of the channel
	 * @return Messages for the connector
	 */
	@Override
	public Multi<? extends Message<?>> decorate(
		final Multi<? extends Message<?>> messages,
		final List<String> channels,
		final Config config) {

		if (!channels.contains(CHANNEL)) {
			return messages;
		}

		// The merge can take many ordinary messages before a signal, when the next ordinary message
		// is always ready. So the priority messages do not go through the merge. They are taken
		// after it, before each ordinary message, because only there the order is final.

		final var ordinary = messages.map(Optional::<Message<?>> of);

		return Multi
			.createBy()
			.merging()
			.withRequests(PREFETCH)
			.streams(signals, ordinary)
			.onItem()
			.transformToMulti(this::withPriorityMessages)
			.withRequests(PREFETCH)
			.concatenate();
	}

	/**
	 * Puts all priority messages that wait before an ordinary message.
	 *
	 * @param ordinary the ordinary message, empty for a signal
	 * @return The priority messages, and then the ordinary message, unless it cannot be sent any more
	 */
	private Multi<Message<?>> withPriorityMessages(final Optional<Message<?>> ordinary) {

		final var messages = new ArrayList<Message<?>>();

		for (var next = priorityMessages.poll(); next != null; next = priorityMessages.poll()) {
			messages.add(next);
		}

		ordinary
			.filter(this::isCurrent)
			.ifPresent(messages::add);

		return Multi
			.createFrom()
			.iterable(messages);
	}

	/**
	 * Checks whether an ordinary message can still be sent. It cannot when a priority message has the
	 * same topic.
	 *
	 * @param message the ordinary message
	 * @return True when the message can be sent
	 */
	private boolean isCurrent(final Message<?> message) {
		return !priorityTopics.contains(topicOf(message));
	}

	private static String topicOf(final Message<?> message) {
		return message
			.getMetadata(SendingMqttMessageMetadata.class)
			.map(SendingMqttMessageMetadata::getTopic)
			.orElse(EMPTY);
	}
}
