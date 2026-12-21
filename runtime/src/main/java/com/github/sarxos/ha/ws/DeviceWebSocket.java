package com.github.sarxos.ha.ws;

import java.util.function.Consumer;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.projection.ModelView;
import com.github.sarxos.ha.runtime.CommandResult;
import com.github.sarxos.ha.runtime.DeviceRegistry;
import com.github.sarxos.ha.runtime.EntityState;
import com.github.sarxos.ha.ws.Messages.CommandDto;
import com.github.sarxos.ha.ws.Messages.DeviceDto;
import com.github.sarxos.ha.ws.Messages.RejectedDto;
import com.github.sarxos.ha.ws.Messages.SnapshotDto;
import com.github.sarxos.ha.ws.Messages.UpdateDto;

import io.quarkus.websockets.next.OnOpen;
import io.quarkus.websockets.next.OnTextMessage;
import io.quarkus.websockets.next.OpenConnections;
import io.quarkus.websockets.next.WebSocket;
import io.quarkus.websockets.next.WebSocketConnection;
import jakarta.enterprise.event.ObservesAsync;
import jakarta.inject.Inject;


/**
 * Browser transport. It sends a snapshot on connect and broadcasts every change. It handles
 * commands like any other transport.
 * <p>
 * Dev mode and tests have it by default. A production build has it only when a page needs it
 * ({@code ha.ws.enabled=true} or {@code ha.panel.always-include=true}), and then
 * {@link DeviceWebSocketCheck} needs a login by default. With {@code ha.ws.enabled=false} no build
 * has it.
 *
 * @author Bartosz Firyn (sarxos)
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

	@Inject
	DeviceRegistry registry;

	@Inject
	ModelView model;

	@Inject
	OpenConnections connections;

	/**
	 * Sends all devices with their entities and current values to a browser that connects.
	 *
	 * @return Snapshot of all devices
	 */
	@OnOpen
	SnapshotDto onOpen() {

		final var devices = model
			.devices()
			.stream()
			.map(DeviceDto::of)
			.toList();

		return new SnapshotDto(devices);
	}

	/**
	 * Handles a command from a browser like a command from any other transport. When the registry
	 * rejects the command, only the sender gets the reason and the current value, so it can revert
	 * its input. An accepted command comes back to all browsers as a change.
	 *
	 * @param command the command
	 * @param connection the connection of the browser that sent the command
	 */
	@OnTextMessage
	void onCommand(final CommandDto command, final WebSocketConnection connection) {

		final var address = command.address();
		final var result = registry.command(address, command.value(), SOURCE);

		if (result instanceof CommandResult.Rejected rejected) {

			final var deviceId = address.device();
			final var entityId = address.entity();
			final var reason = rejected.reason();
			final var current = currentValue(address);
			final var message = new RejectedDto(deviceId, entityId, reason, current);

			connection.sendTextAndAwait(message);
		}
	}

	/**
	 * Sends a change of an entity value to all connected browsers.
	 *
	 * @param change the change
	 */
	void onChanged(@ObservesAsync final Changed<?> change) {

		final var deviceId = change.device();
		final var entityId = change.entity();
		final var value = change.newValue();
		final var overridden = isOverridden(change.address());
		final var source = change.source();

		final var update = new UpdateDto(deviceId, entityId, value, overridden, source);

		connections.forEach(send(update));
	}

	/**
	 * Makes an action that sends a message to one connection.
	 *
	 * @param message the message
	 * @return Action that sends the message to the connection it gets
	 */
	private static Consumer<WebSocketConnection> send(final Object message) {
		return connection -> connection.sendTextAndAwait(message);
	}

	/**
	 * Returns the current value of an entity.
	 *
	 * @param address the entity address
	 * @return Current value, {@code null} when the entity has no value or does not exist
	 */
	private Object currentValue(final EntityAddress address) {
		return registry
			.findEntity(address)
			.map(EntityState::get)
			.orElse(null);
	}

	/**
	 * Tells whether the value of an entity is overridden.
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
