package com.github.sarxos.ha.dev;

import java.time.Duration;
import java.util.List;
import java.util.function.Predicate;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.dev.DevUiMessages.ChangeDto;
import com.github.sarxos.ha.dev.DevUiMessages.CommandResultDto;
import com.github.sarxos.ha.dev.DevUiMessages.DeviceDto;
import com.github.sarxos.ha.dev.DevUiMessages.EntityDto;
import com.github.sarxos.ha.projection.LovelaceCard;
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

	/**
	 * Returns all devices with their entities and current values.
	 *
	 * @return Devices in registration order
	 */
	@JsonRpcDescription("Returns Home Assistant devices with their entities and current values")
	public List<DeviceDto> getDevices() {
		return registry
			.devices()
			.stream()
			.map(this::view)
			.toList();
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

	void onChange(@ObservesAsync final Changed<?> change) {

		final var deviceId = change.device();
		final var entityId = change.entity();
		final var value = change.newValue();
		final var overridden = isOverridden(change.address());
		final var source = change.source();

		final var dto = new ChangeDto(deviceId, entityId, value, overridden, source);

		changes.onNext(dto);
	}

	private DeviceDto view(final DeviceDescriptor device) {

		final var entities = registry
			.entities(device.id())
			.stream()
			.map(HaJsonRpcService::view)
			.toList();

		final var beanClass = device
			.beanClass()
			.getName();

		return new DeviceDto(
			device.id(),
			device.name(),
			device.manufacturer(),
			device.model(),
			beanClass,
			entities);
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

	private boolean isOverridden(final EntityAddress address) {
		return registry
			.findEntity(address)
			.map(EntityState::overridden)
			.orElse(false);
	}

	private static EntityDto view(final EntityState<?> state) {

		final var descriptor = state.descriptor();
		final var kind = descriptor.kind();
		final var component = kind.component();
		final var writable = kind.writable();
		final var valueType = descriptor
			.valueType()
			.getSimpleName();
		final var every = every(descriptor.every());

		return new EntityDto(
			descriptor.id(),
			descriptor.name(),
			component,
			writable,
			valueType,
			descriptor.unit(),
			descriptor.deviceClass(),
			descriptor.stateClass(),
			descriptor.min(),
			descriptor.max(),
			descriptor.step(),
			every,
			descriptor.isComputed(),
			state.get(),
			state.overridden());
	}

	/**
	 * Formats the period of a sampling sensor method or a sampling entity, for example {@code 30s}
	 * or {@code 5m}. Returns {@code null} for an entity without a period, for example a field the
	 * device sets, so the card leaves the cell empty.
	 */
	private static String every(final Duration every) {

		if (every == null) {
			return null;
		}

		final var seconds = every.toSeconds();
		final var minutes = every.toMinutes();
		final var whole = seconds % 60 == 0;

		if (whole) {
			return minutes + "m";
		}

		return seconds + "s";
	}
}
