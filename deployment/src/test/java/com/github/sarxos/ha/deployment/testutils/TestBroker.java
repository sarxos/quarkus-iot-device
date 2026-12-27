package com.github.sarxos.ha.deployment.testutils;

import static java.util.Collections.synchronizedMap;
import static java.util.concurrent.TimeUnit.SECONDS;

import java.io.IOException;
import java.net.ServerSocket;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import io.netty.handler.codec.mqtt.MqttQoS;
import io.smallrye.reactive.messaging.mqtt.internal.MqttTopicHelper;
import io.vertx.core.Vertx;
import io.vertx.core.buffer.Buffer;
import io.vertx.mqtt.MqttEndpoint;
import io.vertx.mqtt.MqttServer;
import io.vertx.mqtt.MqttServerOptions;
import io.vertx.mqtt.MqttTopicSubscription;
import io.vertx.mqtt.messages.MqttPublishMessage;
import io.vertx.mqtt.messages.MqttSubscribeMessage;
import io.vertx.mqtt.messages.MqttUnsubscribeMessage;


/**
 * Smallest MQTT broker for a test, only on this computer. It accepts every client, every
 * subscription and every message. It keeps the retained messages, and sends them to a client once
 * after each subscription, like a real broker. It does not send other messages to subscribers. A
 * test starts and closes it to show the application a broker that comes and goes.
 */
public final class TestBroker implements AutoCloseable {

	/**
	 * A message that a client published.
	 *
	 * @param topic the topic
	 * @param payload the payload
	 */
	private record Publication(
		String topic,
		String payload) {}

	private static final String HOST = "127.0.0.1";

	/**
	 * Seconds to wait until the broker starts or stops.
	 */
	private static final long TIMEOUT = 10;

	private static final boolean IS_DUPLICATE = false;
	private static final boolean IS_RETAINED = true;

	private final Vertx vertx = Vertx.vertx();

	/**
	 * Payloads of the retained messages, by topic, in the order they were added. The broker sends
	 * them in this order, so a test can decide which message comes last.
	 */
	private final Map<String, String> retained = synchronizedMap(new LinkedHashMap<>());

	/**
	 * Messages of all clients, oldest first.
	 */
	private final List<Publication> publications = new CopyOnWriteArrayList<>();

	/**
	 * Hidden, see {@link #start(int)}.
	 */
	private TestBroker() {
		// Started by the factory method.
	}

	/**
	 * Finds a port that nothing uses now, so the application can get its number before the broker
	 * starts.
	 *
	 * @return Free port
	 */
	public static int freePort() {
		try (final var socket = new ServerSocket(0)) {
			return socket.getLocalPort();
		} catch (final IOException e) {
			throw new IllegalStateException("There is no free port", e);
		}
	}

	/**
	 * Starts a broker.
	 *
	 * @param port the port to listen on
	 * @return The broker, ready for clients
	 * @throws Exception when the broker does not start
	 */
	public static TestBroker start(final int port) throws Exception {

		final var broker = new TestBroker();
		final var options = new MqttServerOptions()
			.setHost(HOST)
			.setPort(port);

		MqttServer
			.create(broker.vertx, options)
			.endpointHandler(broker::accept)
			.listen()
			.toCompletionStage()
			.toCompletableFuture()
			.get(TIMEOUT, SECONDS);

		return broker;
	}

	/**
	 * Keeps a retained message, as if a client published it earlier. An empty payload removes the
	 * message of the topic. A new payload of a known topic keeps the place of the topic in the order.
	 *
	 * @param topic the topic
	 * @param payload the payload
	 */
	public void retain(final String topic, final String payload) {
		if (payload.isEmpty()) {
			retained.remove(topic);
		} else {
			retained.put(topic, payload);
		}
	}

	/**
	 * Returns the messages that clients published to a topic.
	 *
	 * @param topic the topic
	 * @return Published payloads, oldest first
	 */
	public List<String> publishedTo(final String topic) {
		return publications
			.stream()
			.filter(publication -> topic.equals(publication.topic()))
			.map(Publication::payload)
			.toList();
	}

	/**
	 * Stops the broker and drops the connections of all clients.
	 *
	 * @throws Exception when the broker does not stop
	 */
	@Override
	public void close() throws Exception {
		vertx
			.close()
			.toCompletionStage()
			.toCompletableFuture()
			.get(TIMEOUT, SECONDS);
	}

	private void accept(final MqttEndpoint client) {
		client
			.subscribeHandler(request -> subscribe(client, request))
			.unsubscribeHandler(request -> unsubscribe(client, request))
			.publishHandler(this::receive)
			.publishAutoAck(true)
			.accept(false);
	}

	private void subscribe(final MqttEndpoint client, final MqttSubscribeMessage request) {

		final var id = request.messageId();
		final var subscriptions = request.topicSubscriptions();
		final var granted = subscriptions
			.stream()
			.map(MqttTopicSubscription::qualityOfService)
			.toList();

		client.subscribeAcknowledge(id, granted);

		subscriptions
			.stream()
			.map(MqttTopicSubscription::topicName)
			.forEach(topicFilter -> sendRetained(client, topicFilter));
	}

	private static void unsubscribe(final MqttEndpoint client, final MqttUnsubscribeMessage request) {

		final var id = request.messageId();

		client.unsubscribeAcknowledge(id);
	}

	private void sendRetained(final MqttEndpoint client, final String topicFilter) {
		retained.forEach((topic, payload) -> {
			if (MqttTopicHelper.matches(topicFilter, topic)) {
				client.publish(
					topic,
					Buffer.buffer(payload),
					MqttQoS.AT_MOST_ONCE,
					IS_DUPLICATE,
					IS_RETAINED);
			}
		});
	}

	private void receive(final MqttPublishMessage message) {

		final var topic = message.topicName();
		final var payload = message
			.payload()
			.toString();

		publications.add(new Publication(topic, payload));

		if (message.isRetain()) {
			retain(topic, payload);
		}
	}
}
