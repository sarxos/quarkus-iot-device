package com.github.sarxos.ha.mqtt;

import static org.apache.commons.lang3.StringUtils.EMPTY;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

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

	private final UnicastProcessor<Message<?>> priorityMessages = UnicastProcessor.create();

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
		priorityMessages.onNext(message);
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

		// The merge takes messages from both sources in turns, so a priority message is the next
		// one or the one after it. The topics are checked after the merge, because only there the
		// order of the messages is final.

		final var ordinary = messages.map(message -> new Item(message, false));
		final var first = priorityMessages.map(message -> new Item(message, true));

		return Multi
			.createBy()
			.merging()
			.withRequests(PREFETCH)
			.streams(first, ordinary)
			.select()
			.where(this::isCurrent)
			.map(Item::message);
	}

	/**
	 * Checks whether a message can still be sent. It cannot when a priority message has the same
	 * topic, and the message itself is not a priority message.
	 *
	 * @param item the message
	 * @return True when the message can be sent
	 */
	private boolean isCurrent(final Item item) {
		return item.isPriority() || !priorityTopics.contains(topicOf(item.message()));
	}

	private static String topicOf(final Message<?> message) {
		return message
			.getMetadata(SendingMqttMessageMetadata.class)
			.map(SendingMqttMessageMetadata::getTopic)
			.orElse(EMPTY);
	}

	/**
	 * A message on the way to the connector.
	 *
	 * @param message the message
	 * @param isPriority true when the message goes before the others
	 */
	private record Item(
		Message<?> message,
		boolean isPriority) {
	}
}
