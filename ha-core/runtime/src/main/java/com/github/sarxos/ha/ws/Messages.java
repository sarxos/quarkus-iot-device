package com.github.sarxos.ha.ws;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.github.sarxos.ha.api.EntityAddress;


/**
 * WebSocket protocol, JSON.
 *
 * <pre>
 * server -> client  {"type":"snapshot","devices":[{"id":..,"name":..,"entities":[{"id":"pump",..}]}]}
 * server -> client  {"type":"changed","device":..,"entity":"pump","value":true,"overridden":false,"source":..}
 * server -> client  {"type":"rejected","device":..,"entity":..,"reason":..,"value":..}   (only to the sender)
 * client -> server  {"device":"beczkochron_01","entity":"pump","value":"ON"}            (device is optional)
 * </pre>
 *
 * A command with an empty value on a read-only sensor removes its override, when overrides are
 * enabled.
 * <p>
 * Every message is a DTO. JSON names are the contract with the browser, so
 * renaming a component in Java does not change the protocol. The extension finds these classes in
 * the index by their Jackson annotations and registers them for reflection in a native image.
 *
 * @author Bartosz Firyn (sarxos)
 */
public final class Messages {

	private Messages() {
		// Never instantiated.
	}

	/**
	 * Command from the browser.
	 *
	 * @param device device identifier, may be {@code null} when the entity is unique
	 * @param entity entity identifier
	 * @param value value in wire format, for example {@code ON} or {@code 42.5}
	 */
	public record CommandDto(
		@JsonProperty("device") String device,
		@JsonProperty("entity") String entity,
		@JsonProperty("value") String value) {

		/**
		 * Returns the address of the commanded entity.
		 *
		 * @return Entity address
		 */
		public EntityAddress address() {
			return new EntityAddress(device, entity);
		}
	}

	/**
	 * All devices with their current values, sent on connect.
	 *
	 * @param type always {@code snapshot}
	 * @param devices the devices
	 */
	public record SnapshotDto(
		@JsonProperty("type") String type,
		@JsonProperty("devices") List<DeviceDto> devices) {

		/**
		 * Creates a snapshot message.
		 *
		 * @param devices the devices
		 */
		public SnapshotDto(final List<DeviceDto> devices) {
			this("snapshot", devices);
		}
	}

	/**
	 * Device in a snapshot.
	 *
	 * @param id device identifier
	 * @param name human readable name
	 * @param entities entities of the device
	 */
	public record DeviceDto(
		@JsonProperty("id") String id,
		@JsonProperty("name") String name,
		@JsonProperty("entities") List<EntityDto> entities) {}

	/**
	 * Entity in a snapshot.
	 *
	 * @param id entity identifier
	 * @param name human readable name
	 * @param kind Home Assistant component, for example {@code switch}
	 * @param unit unit of measurement, omitted when absent
	 * @param min lowest accepted value of a number, omitted otherwise
	 * @param max highest accepted value of a number, omitted otherwise
	 * @param step step of a number, omitted otherwise
	 * @param value current value
	 * @param overridden whether the value is overridden
	 */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record EntityDto(
		@JsonProperty("id") String id,
		@JsonProperty("name") String name,
		@JsonProperty("kind") String kind,
		@JsonProperty("unit") String unit,
		@JsonProperty("min") Double min,
		@JsonProperty("max") Double max,
		@JsonProperty("step") Double step,
		@JsonProperty("value") Object value,
		@JsonProperty("overridden") boolean overridden) {}

	/**
	 * Change of an entity value, sent to all browsers.
	 *
	 * @param type always {@code changed}
	 * @param device device identifier
	 * @param entity entity identifier
	 * @param value new value
	 * @param overridden whether the value is overridden
	 * @param source who caused the change
	 */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record UpdateDto(
		@JsonProperty("type") String type,
		@JsonProperty("device") String device,
		@JsonProperty("entity") String entity,
		@JsonProperty("value") Object value,
		@JsonProperty("overridden") boolean overridden,
		@JsonProperty("source") String source) {

		/**
		 * Creates a change message.
		 *
		 * @param device device identifier
		 * @param entity entity identifier
		 * @param value new value
		 * @param overridden whether the value is overridden
		 * @param source who caused the change
		 */
		public UpdateDto(
			final String device,
			final String entity,
			final Object value,
			final boolean overridden,
			final String source) {

			this("changed", device, entity, value, overridden, source);
		}
	}

	/**
	 * Rejection of a command, sent only to the browser that sent it.
	 *
	 * @param type always {@code rejected}
	 * @param device device identifier
	 * @param entity entity identifier
	 * @param reason why the command was rejected
	 * @param value current value, so the browser can revert its input
	 */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record RejectedDto(
		@JsonProperty("type") String type,
		@JsonProperty("device") String device,
		@JsonProperty("entity") String entity,
		@JsonProperty("reason") String reason,
		@JsonProperty("value") Object value) {

		/**
		 * Creates a rejection message.
		 *
		 * @param device device identifier
		 * @param entity entity identifier
		 * @param reason why the command was rejected
		 * @param value current value
		 */
		public RejectedDto(final String device, final String entity, final String reason, final Object value) {
			this("rejected", device, entity, reason, value);
		}
	}
}
