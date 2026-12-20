package com.github.sarxos.ha.dev;

import java.util.List;
import java.util.function.Predicate;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.dev.DevUiMessages.ChangeDto;
import com.github.sarxos.ha.dev.DevUiMessages.CommandResultDto;
import com.github.sarxos.ha.projection.DeviceView;
import com.github.sarxos.ha.projection.LovelaceCard;
import com.github.sarxos.ha.projection.ModelView;
import com.github.sarxos.ha.runtime.CommandResult;
import com.github.sarxos.ha.runtime.DeviceDescriptor;
import com.github.sarxos.ha.runtime.DeviceRegistry;
import com.github.sarxos.ha.runtime.EntityDescriptor;
import com.github.sarxos.ha.runtime.EntityState;

import io.quarkus.runtime.annotations.JsonRpcDescription;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.operators.multi.processors.BroadcastProcessor;
import jakarta.enterprise.event.ObservesAsync;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Gives data to the Dev UI card. The card calls {@link #getDevices()} once and then listens to
 * {@link #streamChanges()}. It changes values with {@link #command(String, String, String)}.
 * <p>
 * A command from the card is like a command from Home Assistant. The registry validates it in the
 * same way, and the change goes to all transports. The extension registers this class only in dev
 * mode.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
public class HaJsonRpcService {

	/**
	 * Source of changes requested from the Dev UI.
	 */
	public static final String SOURCE = "dev-ui";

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

	/**
	 * Changes of entity values. A broadcast processor drops changes when no card listens.
	 */
	private final BroadcastProcessor<ChangeDto> changes = BroadcastProcessor.create();

	@Inject
	DeviceRegistry registry;

	@Inject
	ModelView model;

	/**
	 * Returns all devices with their entities and current values.
	 *
	 * @return Devices in registration order
	 */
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
	 * Streams changes of entity values.
	 *
	 * @return Changes, from now on
	 */
	@JsonRpcDescription("Streams changes of Home Assistant entity values")
	public Multi<ChangeDto> streamChanges() {
		return changes;
	}

	/**
	 * Sets the value of an entity, like a command from Home Assistant.
	 *
	 * @param device device identifier
	 * @param entity entity identifier
	 * @param value value in wire format, for example {@code ON} or {@code 42.5}
	 * @return Accepted, queued, or rejected with a reason
	 */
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
	 * Passes a change of an entity value to the cards that listen to {@link #streamChanges()}.
	 *
	 * @param change the change
	 */
	void onChange(@ObservesAsync final Changed<?> change) {

		final var deviceId = change.device();
		final var entityId = change.entity();
		final var value = change.newValue();
		final var overridden = isOverridden(change.address());
		final var source = change.source();

		final var dto = new ChangeDto(deviceId, entityId, value, overridden, source);

		changes.onNext(dto);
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
