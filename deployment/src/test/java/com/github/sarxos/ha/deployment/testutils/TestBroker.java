package com.github.sarxos.ha.deployment.testutils;

import static java.util.concurrent.TimeUnit.SECONDS;

import java.io.IOException;
import java.net.ServerSocket;

import io.vertx.core.Vertx;
import io.vertx.mqtt.MqttEndpoint;
import io.vertx.mqtt.MqttServer;
import io.vertx.mqtt.MqttServerOptions;
import io.vertx.mqtt.MqttTopicSubscription;
import io.vertx.mqtt.messages.MqttSubscribeMessage;


/**
 * Smallest MQTT broker for a test, only on this computer. It accepts every client, every
 * subscription and every message, but it does not send messages to subscribers. A test starts and
 * closes it to show the application a broker that comes and goes.
 */
public final class TestBroker implements AutoCloseable {

	private static final String HOST = "127.0.0.1";

	/**
	 * Seconds to wait until the broker starts or stops.
	 */
	private static final long TIMEOUT = 10;

	private final Vertx vertx = Vertx.vertx();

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
			.endpointHandler(TestBroker::accept)
			.listen()
			.toCompletionStage()
			.toCompletableFuture()
			.get(TIMEOUT, SECONDS);

		return broker;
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

	private static void accept(final MqttEndpoint client) {
		client
			.subscribeHandler(request -> subscribe(client, request))
			.publishAutoAck(true)
			.accept(false);
	}

	private static void subscribe(final MqttEndpoint client, final MqttSubscribeMessage request) {

		final var id = request.messageId();
		final var granted = request
			.topicSubscriptions()
			.stream()
			.map(MqttTopicSubscription::qualityOfService)
			.toList();

		client.subscribeAcknowledge(id, granted);
	}
}
