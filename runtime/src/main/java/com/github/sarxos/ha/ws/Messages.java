package com.github.sarxos.ha.ws;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.projection.DeviceView;
import com.github.sarxos.ha.projection.EntityView;


/**
 * WebSocket protocol, JSON.
 *
 * <pre>
 * server -> client  {"type":"snapshot","mqtt_connected":true,"devices":[{"id":..,"name":..,"entities":[{"id":"pump","kind":"switch","writable":true,..}]}]}
 * server -> client  {"type":"changed","device":..,"entity":"pump","value":true,"overridden":false,"source":..}
 * server -> client  {"type":"accepted","device":..,"entity":..,"value":..}
 * server -> client  {"type":"rejected","device":..,"entity":..,"reason":..,"value":..}
 * server -> client  {"type":"queued","device":..,"entity":..}
 * server -> client  {"type":"mqtt","connected":false}
 * server -> client  {"type":"pong"}
 * client -> server  {"device":"beczkochron_01","entity":"pump","value":"ON"}            (device is optional)
 * client -> server  {"type":"ping"}
 * </pre>
 *
 * Every command gets one final answer, {@code accepted} or {@code rejected}, and only its sender
 * gets it. While the device restores its values after a restart, the sender first gets
 * {@code queued}. The final answer to such a command goes to all clients, because the endpoint
 * does not keep the connection that sent it. The current value in an answer lets the page correct
 * its control.
 * <p>
 * The {@code mqtt} message tells that the application connected to the MQTT broker or lost it. It is
 * one state for all devices. The snapshot has the state from the time of the connect.
 * <p>
 * A page can send {@code ping} to check that the application is still there. A network that fails
 * does not close the connection, so without an answer the page would show old values as current.
 * <p>
 * A command with an empty value on a read-only sensor removes its override, when overrides are
 * enabled.
 * <p>
 * Every message is a DTO. JSON names are the contract with the client, so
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
	 * Message from the client, a command or a ping. A command has no type.
	 *
	 * @param type {@code ping} for a ping, {@code null} for a command
	 * @param device device identifier, may be {@code null} when the entity is unique
	 * @param entity entity identifier
	 * @param value value in wire format, for example {@code ON} or {@code 42.5}
	 */
	public record RequestDto(
		@JsonProperty("type") String type,
		@JsonProperty("device") String device,
		@JsonProperty("entity") String entity,
		@JsonProperty("value") String value) {

		/**
		 * Tells whether the client only checks that the application is there.
		 *
		 * @return True for a ping, false for a command
		 */
		public boolean isPing() {
			return "ping".equals(type);
		}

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
	 * @param mqttConnected whether the application is connected to the MQTT broker
	 * @param devices the devices
	 */
	public record SnapshotDto(
		@JsonProperty("type") String type,
		@JsonProperty("mqtt_connected") boolean mqttConnected,
		@JsonProperty("devices") List<DeviceDto> devices) {

		/**
		 * Creates a snapshot message.
		 *
		 * @param mqttConnected whether the application is connected to the MQTT broker
		 * @param devices the devices
		 */
		public SnapshotDto(final boolean mqttConnected, final List<DeviceDto> devices) {
			this("snapshot", mqttConnected, devices);
		}
	}

	/**
	 * Change of the connection between the application and the MQTT broker, sent to all clients.
	 *
	 * @param type always {@code mqtt}
	 * @param connected whether the application is connected to the broker
	 */
	public record MqttDto(
		@JsonProperty("type") String type,
		@JsonProperty("connected") boolean connected) {

		/**
		 * Creates a message about the connection to the broker.
		 *
		 * @param connected whether the application is connected to the broker
		 */
		public MqttDto(final boolean connected) {
			this("mqtt", connected);
		}
	}

	/**
	 * Device in a snapshot.
	 *
	 * @param id device identifier
	 * @param name human readable name
	 * @param manufacturer manufacturer, may be empty
	 * @param model model, may be empty
	 * @param fqcn device FQCN, omitted in production
	 * @param entities entities of the device
	 */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record DeviceDto(
		@JsonProperty("id") String id,
		@JsonProperty("name") String name,
		@JsonProperty("manufacturer") String manufacturer,
		@JsonProperty("model") String model,
		@JsonProperty("bean_class") String fqcn,
		@JsonProperty("entities") List<EntityDto> entities) {

		/**
		 * Makes the message part of a device from its view.
		 *
		 * @param device the device view
		 * @param fqcn device FQCN, {@code null} to leave it out
		 * @return Device in a snapshot
		 */
		public static DeviceDto of(final DeviceView device, final String fqcn) {

			final var entities = device
				.entities()
				.stream()
				.map(EntityDto::of)
				.toList();

			final var id = device.id();
			final var name = device.name();
			final var manufacturer = device.manufacturer();
			final var model = device.model();

			return new DeviceDto(id, name, manufacturer, model, fqcn, entities);
		}
	}

	/**
	 * Entity in a snapshot.
	 *
	 * @param id entity identifier
	 * @param name human readable name
	 * @param kind Home Assistant component, for example {@code switch}
	 * @param writable whether Home Assistant may change the value
	 * @param unit unit of measurement, omitted when absent
	 * @param deviceClass Home Assistant device class, omitted when absent
	 * @param stateClass Home Assistant state class, omitted when absent
	 * @param min lowest accepted value of a number, omitted otherwise
	 * @param max highest accepted value of a number, omitted otherwise
	 * @param step step of a number, omitted otherwise
	 * @param every period of a sampling sensor method or a sampling entity, for example
	 *            {@code 30s}, omitted otherwise
	 * @param computed whether the framework calculates the value from other entities
	 * @param value current value
	 * @param overridden whether the value is overridden
	 */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record EntityDto(
		@JsonProperty("id") String id,
		@JsonProperty("name") String name,
		@JsonProperty("kind") String kind,
		@JsonProperty("writable") boolean writable,
		@JsonProperty("unit") String unit,
		@JsonProperty("device_class") String deviceClass,
		@JsonProperty("state_class") String stateClass,
		@JsonProperty("min") Double min,
		@JsonProperty("max") Double max,
		@JsonProperty("step") Double step,
		@JsonProperty("every") String every,
		@JsonProperty("computed") boolean computed,
		@JsonProperty("value") Object value,
		@JsonProperty("overridden") boolean overridden) {

		/**
		 * Makes the message part of an entity from its view.
		 *
		 * @param entity the entity view
		 * @return Entity in a snapshot
		 */
		public static EntityDto of(final EntityView entity) {

			final var id = entity.id();
			final var name = entity.name();
			final var kind = entity.kind();
			final var writable = entity.writable();
			final var unit = entity.unit();
			final var deviceClass = entity.deviceClass();
			final var stateClass = entity.stateClass();
			final var min = entity.min();
			final var max = entity.max();
			final var step = entity.step();
			final var every = entity.every();
			final var computed = entity.computed();
			final var value = entity.value();
			final var overridden = entity.overridden();

			return new Builder()
				.id(id)
				.name(name)
				.kind(kind)
				.writable(writable)
				.unit(unit)
				.deviceClass(deviceClass)
				.stateClass(stateClass)
				.min(min)
				.max(max)
				.step(step)
				.every(every)
				.computed(computed)
				.value(value)
				.overridden(overridden)
				.build();
		}

		/**
		 * Builder of {@link EntityDto}. Unset attributes stay {@code null} or {@code false}.
		 */
		public static final class Builder {

			private String id;
			private String name;
			private String kind;
			private boolean writable;
			private String unit;
			private String deviceClass;
			private String stateClass;
			private Double min;
			private Double max;
			private Double step;
			private String every;
			private boolean computed;
			private Object value;
			private boolean overridden;

			private Builder() {
				// Created only by EntityDto.of(EntityView).
			}

			/**
			 * Sets the entity identifier.
			 *
			 * @param id the entity identifier
			 * @return This builder
			 */
			public Builder id(final String id) {
				this.id = id;
				return this;
			}

			/**
			 * Sets the human readable name.
			 *
			 * @param name the human readable name
			 * @return This builder
			 */
			public Builder name(final String name) {
				this.name = name;
				return this;
			}

			/**
			 * Sets the Home Assistant component.
			 *
			 * @param kind the Home Assistant component, for example {@code switch}
			 * @return This builder
			 */
			public Builder kind(final String kind) {
				this.kind = kind;
				return this;
			}

			/**
			 * Sets whether Home Assistant may change the value.
			 *
			 * @param writable true when Home Assistant may change the value
			 * @return This builder
			 */
			public Builder writable(final boolean writable) {
				this.writable = writable;
				return this;
			}

			/**
			 * Sets the unit of measurement.
			 *
			 * @param unit the unit of measurement, may be {@code null}
			 * @return This builder
			 */
			public Builder unit(final String unit) {
				this.unit = unit;
				return this;
			}

			/**
			 * Sets the Home Assistant device class.
			 *
			 * @param deviceClass the Home Assistant device class, may be {@code null}
			 * @return This builder
			 */
			public Builder deviceClass(final String deviceClass) {
				this.deviceClass = deviceClass;
				return this;
			}

			/**
			 * Sets the Home Assistant state class.
			 *
			 * @param stateClass the Home Assistant state class, may be {@code null}
			 * @return This builder
			 */
			public Builder stateClass(final String stateClass) {
				this.stateClass = stateClass;
				return this;
			}

			/**
			 * Sets the lowest accepted value of a number.
			 *
			 * @param min the lowest accepted value, may be {@code null}
			 * @return This builder
			 */
			public Builder min(final Double min) {
				this.min = min;
				return this;
			}

			/**
			 * Sets the highest accepted value of a number.
			 *
			 * @param max the highest accepted value, may be {@code null}
			 * @return This builder
			 */
			public Builder max(final Double max) {
				this.max = max;
				return this;
			}

			/**
			 * Sets the step of a number.
			 *
			 * @param step the step of a number, may be {@code null}
			 * @return This builder
			 */
			public Builder step(final Double step) {
				this.step = step;
				return this;
			}

			/**
			 * Sets the formatted sampling period.
			 *
			 * @param every the sampling period, for example {@code 30s}, may be {@code null}
			 * @return This builder
			 */
			public Builder every(final String every) {
				this.every = every;
				return this;
			}

			/**
			 * Sets whether the framework calculates the value from other entities.
			 *
			 * @param computed true for a computed sensor
			 * @return This builder
			 */
			public Builder computed(final boolean computed) {
				this.computed = computed;
				return this;
			}

			/**
			 * Sets the current value.
			 *
			 * @param value the current value, may be {@code null}
			 * @return This builder
			 */
			public Builder value(final Object value) {
				this.value = value;
				return this;
			}

			/**
			 * Sets whether the value is overridden.
			 *
			 * @param overridden true for an overridden value
			 * @return This builder
			 */
			public Builder overridden(final boolean overridden) {
				this.overridden = overridden;
				return this;
			}

			/**
			 * Creates the message part.
			 *
			 * @return New entity in a snapshot
			 */
			public EntityDto build() {
				return new EntityDto(
					id, name, kind, writable,
					unit, deviceClass, stateClass,
					min, max, step,
					every, computed,
					value, overridden);
			}
		}

	}

	/**
	 * Change of an entity value, or of its override only, sent to all clients.
	 *
	 * @param type always {@code changed}
	 * @param device device identifier
	 * @param entity entity identifier
	 * @param value current value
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
	 * Answer to a ping of a client.
	 *
	 * @param type always {@code pong}
	 */
	public record PongDto(
		@JsonProperty("type") String type) {

		/**
		 * Creates an answer to a ping.
		 */
		public PongDto() {
			this("pong");
		}
	}

	/**
	 * Final answer to a command that took effect. When the command changed the value, all clients
	 * also get the change.
	 *
	 * @param type always {@code accepted}
	 * @param device device identifier
	 * @param entity entity identifier
	 * @param value current value, it can already be different from the commanded one
	 */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record AcceptedDto(
		@JsonProperty("type") String type,
		@JsonProperty("device") String device,
		@JsonProperty("entity") String entity,
		@JsonProperty("value") Object value) {

		/**
		 * Creates an answer to an accepted command.
		 *
		 * @param device device identifier
		 * @param entity entity identifier
		 * @param value current value
		 */
		public AcceptedDto(final String device, final String entity, final Object value) {
			this("accepted", device, entity, value);
		}
	}

	/**
	 * Final answer to a command that was refused.
	 *
	 * @param type always {@code rejected}
	 * @param device device identifier
	 * @param entity entity identifier
	 * @param reason why the command was rejected
	 * @param value current value, so the client can revert its input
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

	/**
	 * Notice that a command waits, because its device still restores its values after a restart.
	 * Sent only to the client that sent the command. When the device is ready, the command gets
	 * its final answer, {@link AcceptedDto} or {@link RejectedDto}.
	 *
	 * @param type always {@code queued}
	 * @param device device identifier
	 * @param entity entity identifier
	 */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record QueuedDto(
		@JsonProperty("type") String type,
		@JsonProperty("device") String device,
		@JsonProperty("entity") String entity) {

		/**
		 * Creates a notice of a waiting command.
		 *
		 * @param device device identifier
		 * @param entity entity identifier
		 */
		public QueuedDto(final String device, final String entity) {
			this("queued", device, entity);
		}
	}
}
