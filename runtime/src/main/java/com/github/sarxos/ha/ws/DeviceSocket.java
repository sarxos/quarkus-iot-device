package com.github.sarxos.ha.ws;

import java.util.function.Consumer;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.runtime.CommandResult;
import com.github.sarxos.ha.runtime.DeviceDescriptor;
import com.github.sarxos.ha.runtime.DeviceRegistry;
import com.github.sarxos.ha.runtime.EntityState;
import com.github.sarxos.ha.ws.Messages.CommandDto;
import com.github.sarxos.ha.ws.Messages.DeviceDto;
import com.github.sarxos.ha.ws.Messages.EntityDto;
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
 *
 * @author Bartosz Firyn (sarxos)
 */
@WebSocket(path = "/ws/device")
public class DeviceSocket {

	/**
	 * Source of changes requested over WebSocket.
	 */
	public static final String SOURCE = "websocket";

	@Inject
	DeviceRegistry registry;

	@Inject
	OpenConnections connections;

	@OnOpen
	SnapshotDto onOpen() {

		final var devices = registry
			.devices()
			.stream()
			.map(this::view)
			.toList();

		return new SnapshotDto(devices);
	}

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

	void onChanged(@ObservesAsync final Changed<?> change) {

		final var deviceId = change.device();
		final var entityId = change.entity();
		final var value = change.newValue();
		final var overridden = isOverridden(change.address());
		final var source = change.source();

		final var update = new UpdateDto(deviceId, entityId, value, overridden, source);

		connections.forEach(send(update));
	}

	private DeviceDto view(final DeviceDescriptor device) {

		final var entities = registry
			.entities(device.id())
			.stream()
			.map(DeviceSocket::view)
			.toList();

		return new DeviceDto(device.id(), device.name(), entities);
	}

	private static Consumer<WebSocketConnection> send(final Object message) {
		return connection -> connection.sendTextAndAwait(message);
	}

	private Object currentValue(final EntityAddress address) {
		return registry
			.findEntity(address)
			.map(EntityState::get)
			.orElse(null);
	}

	private boolean isOverridden(final EntityAddress address) {
		return registry
			.findEntity(address)
			.map(EntityState::overridden)
			.orElse(false);
	}

	private static EntityDto view(final EntityState<?> state) {

		final var descriptor = state.descriptor();
		final var kind = descriptor
			.kind()
			.component();

		return new EntityDto(
			descriptor.id(),
			descriptor.name(),
			kind,
			descriptor.unit(),
			descriptor.min(),
			descriptor.max(),
			descriptor.step(),
			state.get(),
			state.overridden());
	}
}
