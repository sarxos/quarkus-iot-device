package com.github.sarxos.ha.mqtt;

import static java.util.concurrent.TimeUnit.MILLISECONDS;
import static org.apache.commons.lang3.exception.ExceptionUtils.getRootCauseMessage;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;
import java.util.function.Supplier;

import org.eclipse.microprofile.reactive.messaging.Channel;
import org.eclipse.microprofile.reactive.messaging.Emitter;
import org.eclipse.microprofile.reactive.messaging.Message;
import org.eclipse.microprofile.reactive.messaging.OnOverflow;

import io.netty.handler.codec.mqtt.MqttQoS;
import io.quarkus.logging.Log;
import io.smallrye.reactive.messaging.mqtt.SendingMqttMessageMetadata;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Sends MQTT messages to the broker, with QoS 1. A message that is not delivered never breaks the
 * caller - the failure is only logged, at most one WARN per minute.
 */
@Singleton
class MqttPublisher {

	/**
	 * QoS of every message - the broker gets the message at least once.
	 */
	static final MqttQoS QOS = MqttQoS.AT_LEAST_ONCE;

	/**
	 * The broker keeps the message as the last value of the topic.
	 */
	private static final boolean RETAINED = true;

	/**
	 * The broker sends the message only to the clients that are subscribed now.
	 */
	private static final boolean NOT_RETAINED = false;

	/**
	 * The broker confirmed the message.
	 */
	private static final boolean DELIVERED = true;

	/**
	 * The broker did not confirm the message.
	 */
	private static final boolean NOT_DELIVERED = false;

	/**
	 * Shortest time between two WARN logs about messages that were not delivered.
	 */
	private static final long WARN_INTERVAL_NANOS = Duration
		.ofMinutes(1)
		.toNanos();

	/**
	 * Messages that were not delivered since the last WARN or the last delivered message.
	 */
	private final AtomicLong undelivered = new AtomicLong();

	/**
	 * Time of the last WARN about messages that were not delivered, from {@link System#nanoTime()}.
	 * It starts one interval in the past, so the first failure is logged at WARN.
	 */
	private final AtomicLong lastWarnAt = new AtomicLong(System.nanoTime() - WARN_INTERVAL_NANOS);

	/**
	 * True after a WARN about messages that were not delivered, until a message is delivered. Then
	 * an INFO tells that the messages go again.
	 */
	private final AtomicBoolean isWarned = new AtomicBoolean();

	@Inject
	@Channel("ha-out")
	@OnOverflow(
		value = OnOverflow.Strategy.BUFFER,
		bufferSize = 1024)
	Emitter<String> out;

	@Inject
	PriorityMessageDecorator priorityMessageDecorator;

	/**
	 * Publishes a retained message, so the broker keeps it as the last value of the topic, for
	 * example a state or a discovery config. An empty payload removes the retained message.
	 *
	 * @param topic the topic
	 * @param payload the payload
	 */
	void publish(final String topic, final String payload) {
		send(topic, payload, RETAINED);
	}

	/**
	 * Publishes a retained message before the messages that wait to be sent, and waits until the
	 * broker confirms it. After it, {@link #publish} and {@link #send(String, String)} do nothing
	 * for this topic, see {@link PriorityMessageDecorator}. Do not call it on the thread of the
	 * MQTT connection, because the confirmation comes on that thread.
	 *
	 * @param topic the topic
	 * @param payload the payload
	 * @param timeout the longest time to wait
	 * @return True when the broker confirmed the message in time
	 */
	boolean publishFirstAndWait(final String topic, final String payload, final Duration timeout) {

		final var delivery = new CompletableFuture<Boolean>();
		final var message = message(topic, payload, RETAINED, delivery);

		Log.debugf("MQTT > %s %s", topic, payload);

		priorityMessageDecorator.send(topic, message);

		return delivery
			.completeOnTimeout(NOT_DELIVERED, timeout.toMillis(), MILLISECONDS)
			.join();
	}

	/**
	 * Sends a message that is not retained, for example an event. Only the clients that are
	 * subscribed at this time get it.
	 *
	 * @param topic the topic
	 * @param payload the payload
	 */
	void send(final String topic, final String payload) {
		send(topic, payload, NOT_RETAINED);
	}

	/**
	 * Sends a message.
	 *
	 * @param topic the topic
	 * @param payload the payload
	 * @param isRetained true when the broker keeps the message as the last value of the topic
	 */
	private void send(
		final String topic,
		final String payload,
		final boolean isRetained) {

		final var delivery = new CompletableFuture<Boolean>();
		final var message = message(topic, payload, isRetained, delivery);

		Log.debugf("MQTT > %s %s", topic, payload);

		try {
			out.send(message);
		} catch (final RuntimeException e) {

			// A full buffer (broker away for long) must never break the control loop that
			// called us.

			onFailed(topic, e, delivery);
		}
	}

	/**
	 * Creates a message for the connector.
	 *
	 * @param topic the topic
	 * @param payload the payload
	 * @param isRetained true when the broker keeps the message as the last value of the topic
	 * @param delivery completed with true when the broker confirms the message, and with false when
	 *            it is not delivered
	 * @return The message
	 */
	private Message<String> message(
		final String topic,
		final String payload,
		final boolean isRetained,
		final CompletableFuture<Boolean> delivery) {

		final var metadata = new SendingMqttMessageMetadata(topic, QOS, isRetained);
		final var deliveryCallback = runOnDelivery(delivery);
		final var failureCallback = runOnFailure(topic, delivery);

		return Message
			.of(payload, deliveryCallback, failureCallback)
			.addMetadata(metadata);
	}

	/**
	 * Returns the function that the connector calls when the broker confirms a message.
	 *
	 * @param delivery result of the delivery
	 * @return Function that calls {@link #onDelivered}
	 */
	private Supplier<CompletionStage<Void>> runOnDelivery(final CompletableFuture<Boolean> delivery) {
		return () -> onDelivered(delivery);
	}

	/**
	 * Returns the function that the connector calls when a message is not delivered.
	 *
	 * @param topic topic of the message
	 * @param delivery result of the delivery
	 * @return Function that calls {@link #onFailed} with the failure
	 */
	private Function<Throwable, CompletionStage<Void>> runOnFailure(
		final String topic,
		final CompletableFuture<Boolean> delivery) {

		return e -> onFailed(topic, e, delivery);
	}

	/**
	 * Called when the broker took a message. After a WARN about failures, logs that the messages
	 * go again.
	 *
	 * @param delivery result of the delivery, completed with {@link #DELIVERED}
	 * @return completed stage
	 */
	private CompletionStage<Void> onDelivered(final CompletableFuture<Boolean> delivery) {

		undelivered.set(0);

		if (isWarned.compareAndSet(true, false)) {
			Log.info("MQTT messages are delivered again");
		}

		delivery.complete(DELIVERED);

		return CompletableFuture.completedFuture(null);
	}

	/**
	 * Called when a message was not delivered - the emitter buffer is full, or the connector
	 * rejected the message (nack). The retained state in Home Assistant can be old until the next
	 * heartbeat.
	 * <p>
	 * At most one WARN per minute, with the number of messages that were not delivered since the
	 * last one. Other failures are logged at DEBUG. Thus a broker that is away for long does not
	 * flood the log, and a late nack of an old message after the broker came back does not log a
	 * new WARN.
	 *
	 * @param topic topic of the message
	 * @param e the failure
	 * @param delivery result of the delivery, completed with {@link #NOT_DELIVERED}
	 * @return completed stage
	 */
	private CompletionStage<Void> onFailed(
		final String topic,
		final Throwable e,
		final CompletableFuture<Boolean> delivery) {

		final var count = undelivered.incrementAndGet();
		final var reason = getRootCauseMessage(e);
		final var now = System.nanoTime();
		final var last = lastWarnAt.get();
		final var isWarnTime = now - last >= WARN_INTERVAL_NANOS;

		if (isWarnTime && lastWarnAt.compareAndSet(last, now)) {

			undelivered.set(0);
			isWarned.set(true);

			Log.warnf("""
				%s MQTT messages were not delivered, the last one to %s - %s. Next failures are \
				logged at DEBUG for one minute.""", count, topic, reason);
		} else {
			Log.debugf("MQTT message to %s not delivered - %s", topic, reason);
		}

		delivery.complete(NOT_DELIVERED);

		return CompletableFuture.completedFuture(null);
	}
}
