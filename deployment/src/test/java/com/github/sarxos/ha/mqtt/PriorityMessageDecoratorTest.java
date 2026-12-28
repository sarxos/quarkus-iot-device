package com.github.sarxos.ha.mqtt;

import static io.netty.handler.codec.mqtt.MqttQoS.AT_LEAST_ONCE;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.eclipse.microprofile.config.Config;
import org.eclipse.microprofile.reactive.messaging.Message;
import org.junit.jupiter.api.Test;

import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.helpers.test.AssertSubscriber;
import io.smallrye.reactive.messaging.mqtt.SendingMqttMessageMetadata;


/**
 * A priority message goes before the messages that wait. Only the messages to its own topic are
 * dropped, all others are still sent. In the same package as the class, because the class is
 * package-private.
 */
class PriorityMessageDecoratorTest {

	private static final String AVAILABILITY = "home/app/availability";

	private static final String STATE = "home/pump/power/state";

	private static final boolean RETAINED = true;

	private static final Config NO_CONFIG = null;

	@Test
	void test_sendsPriorityMessageFirstAndDropsOnlyItsOwnTopic() {

		final var priorityMessageDecorator = new PriorityMessageDecorator();
		final var waiting = Multi
			.createFrom()
			.items(
				message(STATE, "1"),
				message(STATE, "2"),
				message(STATE, "3"),
				message(AVAILABILITY, "online"),
				message(STATE, "4"));

		// The connector takes one message, and the others wait.

		final var connector = decorate(priorityMessageDecorator, "ha-out", waiting);

		connector.request(1);
		priorityMessageDecorator.send(AVAILABILITY, message(AVAILABILITY, "offline"));
		connector.request(Long.MAX_VALUE);

		final var sent = payloads(connector);

		assertThat(sent).containsExactlyInAnyOrder("1", "2", "3", "4", "offline");
		assertThat(sent.indexOf("offline")).isLessThanOrEqualTo(2);
		assertThat(sent).containsSubsequence("1", "2", "3", "4");
	}

	@Test
	void test_leavesOtherChannelsAsTheyAre() {

		final var priorityMessageDecorator = new PriorityMessageDecorator();
		final var waiting = Multi
			.createFrom()
			.item(message(AVAILABILITY, "online"));

		priorityMessageDecorator.send(AVAILABILITY, message(AVAILABILITY, "offline"));

		final var connector = decorate(priorityMessageDecorator, "meter", waiting);

		connector.request(Long.MAX_VALUE);

		assertThat(payloads(connector)).containsExactly("online");
	}

	private static AssertSubscriber<Message<?>> decorate(
		final PriorityMessageDecorator priorityMessageDecorator,
		final String channel,
		final Multi<? extends Message<?>> messages) {

		final var connector = AssertSubscriber.<Message<?>> create();

		priorityMessageDecorator
			.decorate(messages, List.of(channel), NO_CONFIG)
			.<Message<?>> map(message -> message)
			.subscribe()
			.withSubscriber(connector);

		return connector;
	}

	private static List<Object> payloads(final AssertSubscriber<Message<?>> connector) {
		return connector
			.getItems()
			.stream()
			.<Object> map(Message::getPayload)
			.toList();
	}

	private static Message<?> message(final String topic, final String payload) {

		final var metadata = new SendingMqttMessageMetadata(topic, AT_LEAST_ONCE, RETAINED);

		return Message
			.of(payload)
			.addMetadata(metadata);
	}
}
