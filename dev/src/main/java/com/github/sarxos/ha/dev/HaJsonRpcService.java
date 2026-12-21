package com.github.sarxos.ha.dev;

import java.util.List;
import java.util.function.Predicate;

import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.projection.DeviceView;
import com.github.sarxos.ha.projection.LovelaceCard;
import com.github.sarxos.ha.projection.ModelView;
import com.github.sarxos.ha.runtime.CommandResult;
import com.github.sarxos.ha.runtime.DeviceDescriptor;
import com.github.sarxos.ha.runtime.DeviceRegistry;
import com.github.sarxos.ha.runtime.EntityDescriptor;
import com.github.sarxos.ha.runtime.EntityState;

import io.quarkus.runtime.annotations.DevMCPEnableByDefault;
import io.quarkus.runtime.annotations.JsonRpcDescription;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * JSON-RPC methods of the extension in dev mode. They have two users:
 * <ul>
 * <li>The Lovelace page of the Dev UI ({@code qwc-ha-lovelace.js}) lists the devices and shows
 * their dashboard cards.</li>
 * <li>Dev MCP gives the methods to AI agents as tools, with the descriptions from
 * {@link JsonRpcDescription}. An agent can read the devices and send commands. The Dev MCP server
 * is off until the user turns it on, for example with {@code quarkus.dev-mcp.enabled=true}. With
 * {@link DevMCPEnableByDefault} the user does not have to turn on every tool too.</li>
 * </ul>
 * The devices page does not use them. It is the service panel, which talks to the WebSocket
 * endpoint.
 * <p>
 * A command is like a command from Home Assistant. The registry validates it in the same way, and
 * the change goes to all transports. The extension registers this class only in dev mode.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
public class HaJsonRpcService {

	/**
	 * Source of changes that an agent requested with a Dev MCP tool.
	 */
	public static final String SOURCE = "dev-mcp";

	/**
	 * Value of {@link CommandResultDto#accepted()} for a command that is not rejected.
	 */
	private static final boolean ACCEPTED = true;

	/**
	 * Value of {@link CommandResultDto#accepted()} for a rejected command.
	 */
	private static final boolean REJECTED = false;

	/**
	 * Value of {@link CommandResultDto#queued()} for a command that waits.
	 */
	private static final boolean QUEUED = true;

	/**
	 * Value of {@link CommandResultDto#queued()} for a command that does not wait.
	 */
	private static final boolean NOT_QUEUED = false;

	@Inject
	DeviceRegistry registry;

	@Inject
	ModelView model;

	/**
	 * Returns all devices with their entities and current values.
	 *
	 * @return Devices in registration order
	 */
	@DevMCPEnableByDefault
	@JsonRpcDescription("Returns devices of the application with their entities and current values")
	public List<DeviceView> getDevices() {
		return model.devices();
	}

	/**
	 * Returns the YAML of a Home Assistant dashboard card with the entities of one device.
	 *
	 * @param device device identifier
	 * @return YAML of the card
	 * @throws IllegalArgumentException when no device has the identifier
	 */
	@DevMCPEnableByDefault
	@JsonRpcDescription("Returns the YAML of a Home Assistant dashboard card with the entities of a device")
	public String getLovelaceCard(@JsonRpcDescription("Device identifier") final String device) {

		final var descriptor = registry
			.devices()
			.stream()
			.filter(deviceWithSameIdAs(device))
			.findFirst()
			.orElseThrow(() -> new IllegalArgumentException("No device has id " + device));

		final var entities = registry
			.entities(device)
			.stream()
			.<EntityDescriptor> map(EntityState::descriptor)
			.toList();

		return LovelaceCard.yaml(descriptor, entities);
	}

	/**
	 * Sets the value of an entity, like a command from Home Assistant.
	 *
	 * @param device device identifier
	 * @param entity entity identifier
	 * @param value value in wire format, for example {@code ON} or {@code 42.5}
	 * @return Accepted, queued, or rejected with a reason
	 */
	@DevMCPEnableByDefault
	@JsonRpcDescription("Sets the value of a Home Assistant entity, like a command from Home Assistant")
	public CommandResultDto command(
		@JsonRpcDescription("Device identifier") final String device,
		@JsonRpcDescription("Entity identifier") final String entity,
		@JsonRpcDescription("Value in wire format, for example ON, OFF or 42.5") final String value) {

		final var address = new EntityAddress(device, entity);
		final var result = registry.command(address, value, SOURCE);

		if (result instanceof CommandResult.Rejected rejected) {
			return new CommandResultDto(REJECTED, NOT_QUEUED, rejected.reason());
		}

		if (result instanceof CommandResult.Queued) {
			return new CommandResultDto(ACCEPTED, QUEUED, null);
		}

		return new CommandResultDto(ACCEPTED, NOT_QUEUED, null);
	}

	/**
	 * Makes a predicate that finds a device by its identifier.
	 *
	 * @param id the device identifier
	 * @return Predicate that is true for the device with this identifier
	 */
	private static Predicate<DeviceDescriptor> deviceWithSameIdAs(final String id) {
		return candidate -> candidate
			.id()
			.equals(id);
	}
}
