package com.github.sarxos.ha.deployment;

import static java.util.concurrent.TimeUnit.SECONDS;

import java.util.List;
import java.util.concurrent.CompletableFuture;

import org.eclipse.microprofile.reactive.messaging.Message;
import org.eclipse.microprofile.reactive.messaging.Metadata;
import org.jboss.shrinkwrap.api.asset.StringAsset;

import io.netty.handler.codec.mqtt.MqttProperties;
import io.netty.handler.codec.mqtt.MqttQoS;
import io.smallrye.reactive.messaging.memory.TestingConnector;
import io.smallrye.reactive.messaging.mqtt.ReceivingMqttMessageMetadata;
import io.smallrye.reactive.messaging.mqtt.SendingMqttMessageMetadata;
import io.vertx.core.buffer.Buffer;
import io.vertx.mutiny.mqtt.messages.MqttPublishMessage;


/**
 * Retained states and discovery configs sent by the broker to the application, commands from Home
 * Assistant, and messages the application publishes, for the MQTT tests. Works with the in-memory
 * testing connector.
 */
final class RetainedStates {

	/**
	 * Path of the config that {@link #RESTORE_CONFIG} goes to in the test application.
	 */
	static final String CONFIG_RESOURCE = "META-INF/microprofile-config.properties";

	/**
	 * Config that turns the restore on, with the default window of 3 seconds. The test kit turns
	 * the restore off with config ordinal 275, above application.properties, so
	 * {@code overrideConfigKey} cannot turn it on again. This config has a higher ordinal.
	 */
	static final StringAsset RESTORE_CONFIG = new StringAsset("""
		config_ordinal=300
		quarkus.iot-device.mqtt.restore-window=3s
		""");

	private static final String RESTORE_CHANNEL = "ha-restore";
	private static final String COMMAND_CHANNEL = "ha-commands";
	private static final String DISCOVERY_CHANNEL = "ha-discovery";
	private static final String OUT_CHANNEL = "ha-out";

	private static final int MESSAGE_ID = 0;
	private static final boolean IS_DUPLICATE = false;
	private static final boolean IS_RETAINED = true;
	private static final boolean IS_NOT_RETAINED = false;
	private static final long ACK_TIMEOUT_SECONDS = 5;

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
		final var metadata = metadata(topic, payload, IS_RETAINED);

		mqtt
			.<String> incoming(RESTORE_CHANNEL)
			.deliver(payload, metadata);
	}

	/**
	 * Delivers a command from Home Assistant to an entity, as the broker does, not retained.
	 *
	 * @param mqtt the testing connector
	 * @param deviceId the device identifier
	 * @param entityId the entity identifier
	 * @param payload the value in wire format
	 */
	static void deliverCommand(
		final TestingConnector mqtt,
		final String deviceId,
		final String entityId,
		final String payload) {

		final var topic = String.join("/", "home", deviceId, entityId, "set");
		final var metadata = metadata(topic, payload, IS_NOT_RETAINED);

		mqtt
			.<String> incoming(COMMAND_CHANNEL)
			.deliver(payload, metadata);
	}

	/**
	 * Delivers a retained discovery config, as the broker does right after the application
	 * subscribes. Waits until the application has processed it, because nothing else shows when
	 * a config is collected.
	 *
	 * @param mqtt the testing connector
	 * @param topic the discovery topic
	 * @param payload the config, JSON
	 */
	static void deliverConfig(final TestingConnector mqtt, final String topic, final String payload) {

		final var metadata = metadata(topic, payload, IS_RETAINED);
		final var acked = new CompletableFuture<Void>();
		final var message = Message.of(payload, Metadata.of(metadata), () -> {
			acked.complete(null);
			return CompletableFuture.completedFuture(null);
		});

		// The testing connector passes a message as it is, so the acknowledgement comes back.

		mqtt
			.<Message<String>> incoming(DISCOVERY_CHANNEL)
			.deliver(message);

		acked
			.orTimeout(ACK_TIMEOUT_SECONDS, SECONDS)
			.join();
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

		return publishedTo(mqtt, topic(deviceId, entityId));
	}

	/**
	 * Returns the messages the application published to a topic.
	 *
	 * @param mqtt the testing connector
	 * @param topic the topic
	 * @return Published payloads, oldest first
	 */
	static List<String> publishedTo(final TestingConnector mqtt, final String topic) {
		return sentTo(mqtt, topic)
			.stream()
			.map(Message::getPayload)
			.toList();
	}

	/**
	 * Returns the messages the application sent to a topic, with their metadata.
	 *
	 * @param mqtt the testing connector
	 * @param topic the topic
	 * @return Sent messages, oldest first
	 */
	static List<? extends Message<String>> sentTo(final TestingConnector mqtt, final String topic) {
		return mqtt
			.<String> outgoing(OUT_CHANNEL)
			.sent()
			.stream()
			.filter(message -> isSentTo(message, topic))
			.toList();
	}

	/**
	 * Checks whether the application sent a message as retained.
	 *
	 * @param message the sent message
	 * @return True when the broker keeps the message as the last value of the topic
	 */
	static boolean isRetained(final Message<?> message) {
		return message
			.getMetadata(SendingMqttMessageMetadata.class)
			.map(SendingMqttMessageMetadata::isRetain)
			.orElse(false);
	}

	private static ReceivingMqttMessageMetadata metadata(
		final String topic,
		final String payload,
		final boolean isRetained) {

		final var buffer = Buffer.buffer(payload);
		final var properties = new MqttProperties();
		final var message = MqttPublishMessage.create(
			MESSAGE_ID,
			MqttQoS.AT_LEAST_ONCE,
			IS_DUPLICATE,
			isRetained,
			topic,
			buffer,
			properties);

		return new ReceivingMqttMessageMetadata(message);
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
