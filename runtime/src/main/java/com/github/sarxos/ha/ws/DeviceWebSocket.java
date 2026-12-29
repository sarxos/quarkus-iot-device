package com.github.sarxos.ha.ws;

import java.time.Duration;
import java.util.Objects;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.projection.DeviceView;
import com.github.sarxos.ha.projection.ModelView;
import com.github.sarxos.ha.runtime.BrokerConnection;
import com.github.sarxos.ha.runtime.BrokerConnectionChangedEvent;
import com.github.sarxos.ha.runtime.CommandResult;
import com.github.sarxos.ha.runtime.CommandResult.Accepted;
import com.github.sarxos.ha.runtime.CommandResult.Queued;
import com.github.sarxos.ha.runtime.CommandResult.Rejected;
import com.github.sarxos.ha.runtime.DeviceRegistry;
import com.github.sarxos.ha.runtime.EntityState;
import com.github.sarxos.ha.runtime.OverrideChangedEvent;
import com.github.sarxos.ha.runtime.QueuedCommandCompletedEvent;
import com.github.sarxos.ha.runtime.Values;
import com.github.sarxos.ha.ws.Messages.AcceptedDto;
import com.github.sarxos.ha.ws.Messages.DeviceDto;
import com.github.sarxos.ha.ws.Messages.MqttDto;
import com.github.sarxos.ha.ws.Messages.PongDto;
import com.github.sarxos.ha.ws.Messages.QueuedDto;
import com.github.sarxos.ha.ws.Messages.RejectedDto;
import com.github.sarxos.ha.ws.Messages.RequestDto;
import com.github.sarxos.ha.ws.Messages.SnapshotDto;
import com.github.sarxos.ha.ws.Messages.UpdateDto;

import io.quarkus.logging.Log;
import io.quarkus.runtime.LaunchMode;
import io.quarkus.websockets.next.OnOpen;
import io.quarkus.websockets.next.OnTextMessage;
import io.quarkus.websockets.next.OpenConnections;
import io.quarkus.websockets.next.UserData.TypedKey;
import io.quarkus.websockets.next.WebSocket;
import io.quarkus.websockets.next.WebSocketConnection;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.ObservesAsync;
import jakarta.inject.Inject;


/**
 * WebSocket transport, for browsers and other clients. It sends a snapshot on connect and
 * broadcasts every change. It handles commands like any other transport.
 * <p>
 * Every message with a value is made and sent in one registry transaction. So messages go out in
 * the order of the values, and the last message that a client gets has the current value. Sending
 * does not wait for the client, so the registry lock is held only for a moment.
 * <p>
 * Dev mode and tests have it by default. A production build has it only when a page needs it
 * ({@code quarkus.iot-device.ws.enabled=true} or
 * {@code quarkus.iot-device.panel.always-include=true}), and then {@link DeviceWebSocketCheck}
 * needs a login by default. With {@code quarkus.iot-device.ws.enabled=false} no build has it.
 */
@WebSocket(path = DeviceWebSocket.PATH, endpointId = DeviceWebSocket.ENDPOINT_ID)
public class DeviceWebSocket {

	/**
	 * Identifier of the endpoint, so {@link DeviceWebSocketCheck} guards only this endpoint.
	 */
	public static final String ENDPOINT_ID = "ha-device";

	/**
	 * Path of the endpoint, from the HTTP root path of the application. The service panel connects
	 * to it.
	 */
	public static final String PATH = "/ws/device";

	/**
	 * Source of changes requested over WebSocket.
	 */
	public static final String SOURCE = "websocket";

	/**
	 * How long a client can take to get one message.
	 */
	private static final Duration SEND_TIMEOUT = Duration.ofSeconds(10);

	/**
	 * Marks the connection of a client that stopped reading. Such a client gets no more messages.
	 */
	private static final TypedKey<Boolean> ABANDONED = TypedKey.forBoolean("abandoned");

	@Inject
	DeviceRegistry registry;

	@Inject
	ModelView model;

	@Inject
	BrokerConnection broker;

	@Inject
	OpenConnections connections;

	/**
	 * Sends all devices with their entities and current values, and the state of the connection to
	 * the MQTT broker, to a client that connects.
	 *
	 * @param connection the connection of the client
	 */
	@OnOpen
	void onOpen(final WebSocketConnection connection) {
		registry.transaction(() -> send(connection, snapshot()));
	}

	/**
	 * Handles a message from a client, a command or a ping. A command is handled like a command
	 * from any other transport. Its sender always gets an answer, also when the value does not
	 * change, so the page knows when to stop showing the requested value.
	 *
	 * @param request the message
	 * @param connection the connection of the client that sent the message
	 */
	@OnTextMessage
	void onRequest(final RequestDto request, final WebSocketConnection connection) {

		if (request.isPing()) {
			send(connection, new PongDto());
			return;
		}

		final var address = request.address();
		final var value = request.value();

		// The command and its answer are one transaction. Otherwise the device could get ready
		// between them, and the final answer to a waiting command would go out before the notice
		// that the command waits.

		registry.transaction(() -> {
			final var result = registry.command(address, value, SOURCE);
			send(connection, answer(address, result));
		});
	}

	/**
	 * Sends the final result of a command that waited until its device was ready. The endpoint does
	 * not know which client sent the command, so all clients get the answer.
	 *
	 * @param completed the command with its result
	 */
	void onQueuedCommandCompleted(@Observes final QueuedCommandCompletedEvent completed) {

		final var isFromClient = SOURCE.equals(completed.source());

		if (isFromClient) {
			broadcast(answer(completed.address(), completed.result()));
		}
	}

	/**
	 * Sends a change of an entity value to all connected clients. Changes come on many threads, so
	 * an older change can come after a newer one. An older change is not sent, because the clients
	 * would keep its value.
	 *
	 * @param change the change
	 */
	void onChanged(@ObservesAsync final Changed<?> change) {
		registry.transaction(() -> {

			final var address = change.address();
			final var current = currentValue(address);
			final var changed = Values.visible(change.newValue());
			final var isLatest = Objects.equals(changed, current);

			if (isLatest) {
				broadcast(update(address, change.source()));
			}
		});
	}

	/**
	 * Sends the start or the end of an override that did not change the value.
	 *
	 * @param change the change of the override
	 */
	void onOverrideChanged(@ObservesAsync final OverrideChangedEvent change) {
		registry.transaction(() -> broadcast(update(change.address(), change.source())));
	}

	/**
	 * Informs all clients that the application connected to the MQTT broker or lost it. Two events
	 * can come in the opposite order, so the message has the state of this moment and not of the
	 * event.
	 *
	 * @param change the change of the connection
	 */
	void onBrokerConnectionChanged(@ObservesAsync final BrokerConnectionChangedEvent change) {
		registry.transaction(() -> broadcast(new MqttDto(broker.isConnected())));
	}

	/**
	 * Makes the snapshot of all devices.
	 *
	 * @return Message with the state of the broker connection, all devices, their entities and
	 *         current values
	 */
	private SnapshotDto snapshot() {

		final var devices = model.devices();
		final var dtos = devices
			.stream()
			.map(DeviceWebSocket::toDto)
			.toList();

		final var isMqttConnected = broker.isConnected();

		return new SnapshotDto(isMqttConnected, dtos);
	}

	/**
	 * Makes the message about a change.
	 *
	 * @param address address of the entity that changed
	 * @param source who caused the change
	 * @return Message with the current value and override of the entity
	 */
	private UpdateDto update(final EntityAddress address, final String source) {

		final var deviceId = address.device();
		final var entityId = address.entity();
		final var value = currentValue(address);
		final var overridden = isOverridden(address);

		return new UpdateDto(deviceId, entityId, value, overridden, source);
	}

	/**
	 * Makes the answer to a command.
	 *
	 * @param address the address from the command
	 * @param result the result of the command
	 * @return Message for the client
	 */
	private Object answer(final EntityAddress address, final CommandResult result) {

		final var deviceId = address.device();
		final var entityId = address.entity();
		final var current = currentValue(address);

		return switch (result) {
			case Accepted() -> new AcceptedDto(deviceId, entityId, current);
			case Rejected(final var reason) -> new RejectedDto(deviceId, entityId, reason, current);
			case Queued() -> new QueuedDto(deviceId, entityId);
		};
	}

	/**
	 * Makes the message part of a device. The name of its class helps only a developer, so a
	 * production application does not tell it to clients.
	 *
	 * @param device the device view
	 * @return Device in a snapshot
	 */
	private static DeviceDto toDto(final DeviceView device) {

		final var isFqcnVisible = LaunchMode
			.current()
			.isDevOrTest();

		final var fqcn = isFqcnVisible ? device.beanClass() : null;

		return DeviceDto.of(device, fqcn);
	}

	/**
	 * Sends a message to all clients connected to this endpoint. The application can have other
	 * WebSocket endpoints, and their connections do not get it.
	 *
	 * @param message the message
	 */
	private void broadcast(final Object message) {
		connections
			.findByEndpointId(ENDPOINT_ID)
			.forEach(connection -> send(connection, message));
	}

	/**
	 * Sends a message and does not wait until the client gets it. So a client that lost its
	 * network cannot stop the messages for the other clients.
	 * <p>
	 * A client can also stop reading and keep the connection open, for example a page that a phone
	 * put to sleep. Its messages wait in memory. When one of them waits longer than
	 * {@link #SEND_TIMEOUT}, the endpoint abandons the client and sends it nothing more.
	 *
	 * @param connection the connection of the client
	 * @param message the message
	 */
	private static void send(final WebSocketConnection connection, final Object message) {

		if (isAbandoned(connection)) {
			return;
		}

		connection
			.sendText(message)
			.ifNoItem()
			.after(SEND_TIMEOUT)
			.fail()
			.subscribe()
			.with(_ -> {}, e -> abandon(connection, e));
	}

	/**
	 * Stops sending messages to a client and closes its connection. The close waits behind the
	 * messages that the client did not read yet. So a page that wakes up reads them, then sees that
	 * the connection is closed, connects again and gets a new snapshot.
	 *
	 * @param connection the connection of the client
	 * @param cause why the message was not sent
	 */
	private static void abandon(final WebSocketConnection connection, final Throwable cause) {

		final var previous = connection
			.userData()
			.put(ABANDONED, true);

		final var isAlreadyAbandoned = previous != null;

		if (isAlreadyAbandoned || connection.isClosed()) {
			return;
		}

		final var id = connection.id();

		Log.debugf(cause, "Client %s did not get a message, closing its connection", id);

		connection
			.close()
			.subscribe()
			.with(_ -> {}, e -> Log.debugf(e, "Connection of client %s was not closed", id));
	}

	/**
	 * Checks whether the client stopped reading its messages.
	 *
	 * @param connection the connection of the client
	 * @return True when the client gets no more messages
	 */
	private static boolean isAbandoned(final WebSocketConnection connection) {
		return connection
			.userData()
			.get(ABANDONED) != null;
	}

	/**
	 * Returns the current value of an entity, as the clients see it.
	 *
	 * @param address the entity address
	 * @return Current value, {@code null} when the entity has no value or does not exist
	 */
	private Object currentValue(final EntityAddress address) {
		return registry
			.findEntity(address)
			.map(EntityState::get)
			.map(Values::visible)
			.orElse(null);
	}

	/**
	 * Checks whether the value of an entity is overridden.
	 *
	 * @param address the entity address
	 * @return True when the value is overridden, false also when the entity does not exist
	 */
	private boolean isOverridden(final EntityAddress address) {
		return registry
			.findEntity(address)
			.map(EntityState::overridden)
			.orElse(false);
	}
}
