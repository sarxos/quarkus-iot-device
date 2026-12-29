package com.github.sarxos.ha.testkit;

import static java.util.concurrent.CompletableFuture.completedFuture;
import static java.util.concurrent.TimeUnit.SECONDS;

import java.util.concurrent.CompletableFuture;

import org.eclipse.microprofile.reactive.messaging.Message;
import org.eclipse.microprofile.reactive.messaging.Metadata;
import org.eclipse.microprofile.reactive.messaging.spi.Connector;

import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.mqtt.Topics;

import io.netty.handler.codec.mqtt.MqttProperties;
import io.netty.handler.codec.mqtt.MqttQoS;
import io.smallrye.reactive.messaging.memory.TestingConnector;
import io.smallrye.reactive.messaging.mqtt.ReceivingMqttMessageMetadata;
import io.vertx.core.buffer.Buffer;
import io.vertx.mutiny.mqtt.messages.MqttPublishMessage;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Plays the broker after a restart of the application. It delivers states that the broker retained
 * before the restart, through the in-memory testing connector.
 */
@Singleton
public class RetainedStates {

	private static final String RESTORE_CHANNEL = "ha-restore";
	private static final int MESSAGE_ID = 0;
	private static final boolean IS_DUPLICATE = false;
	private static final boolean IS_RETAINED = true;
	private static final long ACK_TIMEOUT_SECONDS = 5;

	@Inject
	@Connector(TestingConnector.CONNECTOR)
	TestingConnector mqtt;

	@Inject
	Topics topics;

	/**
	 * Delivers a retained state and waits until the application has processed it, so the test can
	 * check the device right after it.
	 *
	 * @param address the entity address
	 * @param payload the value in wire format
	 */
	void deliver(final EntityAddress address, final String payload) {

		final var topic = topics.state(address);
		final var received = receivedFromBroker(topic, payload);
		final var metadata = Metadata.of(received);
		final var processed = new CompletableFuture<Void>();
		final var message = Message.of(payload, metadata, () -> {
			processed.complete(null);
			return completedFuture(null);
		});

		// The testing connector passes a message as it is, so the acknowledgement of the
		// application comes back here.

		mqtt
			.<Message<String>> incoming(RESTORE_CHANNEL)
			.deliver(message);

		processed
			.orTimeout(ACK_TIMEOUT_SECONDS, SECONDS)
			.join();
	}

	/**
	 * Creates the metadata of a retained message, which the application reads the topic from.
	 *
	 * @param topic the state topic of the entity
	 * @param payload the value in wire format
	 * @return Metadata of a message received from the broker
	 */
	private static ReceivingMqttMessageMetadata receivedFromBroker(
		final String topic,
		final String payload) {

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

		return new ReceivingMqttMessageMetadata(message);
	}
}
