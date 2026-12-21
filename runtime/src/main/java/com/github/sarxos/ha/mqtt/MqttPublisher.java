package com.github.sarxos.ha.mqtt;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import org.apache.commons.lang3.exception.ExceptionUtils;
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
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
class MqttPublisher {

	/**
	 * QoS of every message - the broker gets the message at least once.
	 */
	static final MqttQoS QOS = MqttQoS.AT_LEAST_ONCE;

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

	/**
	 * Publishes a retained message, so the broker keeps it as the last value of the topic, for
	 * example a state or a discovery config. An empty payload removes the retained message.
	 *
	 * @param topic the topic
	 * @param payload the payload
	 */
	void publish(final String topic, final String payload) {
		send(topic, payload, true);
	}

	/**
	 * Sends a message that is not retained, for example an event. Only the clients that are
	 * subscribed at this time get it.
	 *
	 * @param topic the topic
	 * @param payload the payload
	 */
	void send(final String topic, final String payload) {
		send(topic, payload, false);
	}

	private void send(final String topic, final String payload, final boolean isRetained) {

		final var metadata = new SendingMqttMessageMetadata(topic, QOS, isRetained);
		final var message = Message
			.of(payload, this::onDelivered, e -> onFailed(topic, e))
			.addMetadata(metadata);

		Log.debugf("MQTT > %s %s", topic, payload);

		try {
			out.send(message);
		} catch (final RuntimeException e) {

			// A full buffer (broker away for long) must never break the control loop that
			// called us.

			onFailed(topic, e);
		}
	}

	/**
	 * Called when the broker took a message. After a WARN about failures, logs that the messages
	 * go again.
	 *
	 * @return completed stage
	 */
	private CompletionStage<Void> onDelivered() {

		undelivered.set(0);

		if (isWarned.compareAndSet(true, false)) {
			Log.info("MQTT messages are delivered again");
		}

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
	 * @return completed stage
	 */
	private CompletionStage<Void> onFailed(final String topic, final Throwable e) {

		final var count = undelivered.incrementAndGet();
		final var reason = ExceptionUtils.getRootCauseMessage(e);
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

		return CompletableFuture.completedFuture(null);
	}
}
