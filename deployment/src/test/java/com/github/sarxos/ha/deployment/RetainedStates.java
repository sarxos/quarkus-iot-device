package com.github.sarxos.ha.deployment;

import java.util.List;

import org.eclipse.microprofile.reactive.messaging.Message;

import io.netty.handler.codec.mqtt.MqttProperties;
import io.netty.handler.codec.mqtt.MqttQoS;
import io.smallrye.reactive.messaging.memory.TestingConnector;
import io.smallrye.reactive.messaging.mqtt.ReceivingMqttMessageMetadata;
import io.smallrye.reactive.messaging.mqtt.SendingMqttMessageMetadata;
import io.vertx.core.buffer.Buffer;
import io.vertx.mutiny.mqtt.messages.MqttPublishMessage;


/**
 * Retained states sent by the broker to the application, and states the application publishes,
 * for the restore tests. Works with the in-memory testing connector.
 */
final class RetainedStates {

	private static final String RESTORE_CHANNEL = "ha-restore";
	private static final String OUT_CHANNEL = "ha-out";

	private static final int MESSAGE_ID = 0;
	private static final boolean IS_DUPLICATE = false;
	private static final boolean IS_RETAINED = true;

	/**
	 * Utility class, no instances.
	 */
	private RetainedStates() {
	}

	/**
	 * Delivers a retained state, as the broker does right after the application subscribes.
	 *
	 * @param mqtt the testing connector
	 * @param deviceId the device identifier
	 * @param entityId the entity identifier
	 * @param payload the value in wire format
	 */
	static void deliver(
		final TestingConnector mqtt,
		final String deviceId,
		final String entityId,
		final String payload) {

		final var topic = topic(deviceId, entityId);
		final var buffer = Buffer.buffer(payload);
		final var properties = new MqttProperties();
		final var message = MqttPublishMessage.create(
			MESSAGE_ID,
			MqttQoS.AT_LEAST_ONCE,
			IS_DUPLICATE,
			IS_RETAINED,
			topic,
			buffer,
			properties);
		final var metadata = new ReceivingMqttMessageMetadata(message);

		mqtt
			.<String> incoming(RESTORE_CHANNEL)
			.deliver(payload, metadata);
	}

	/**
	 * Returns the states the application published for an entity.
	 *
	 * @param mqtt the testing connector
	 * @param deviceId the device identifier
	 * @param entityId the entity identifier
	 * @return Published values in wire format, oldest first
	 */
	static List<String> published(
		final TestingConnector mqtt,
		final String deviceId,
		final String entityId) {

		final var topic = topic(deviceId, entityId);

		return mqtt
			.<String> outgoing(OUT_CHANNEL)
			.sent()
			.stream()
			.filter(message -> isSentTo(message, topic))
			.map(Message::getPayload)
			.toList();
	}

	private static String topic(final String deviceId, final String entityId) {
		return String.join("/", "home", deviceId, entityId, "state");
	}

	private static boolean isSentTo(final Message<?> message, final String topic) {
		return message
			.getMetadata(SendingMqttMessageMetadata.class)
			.map(SendingMqttMessageMetadata::getTopic)
			.map(topic::equals)
			.orElse(false);
	}
}
