package com.github.sarxos.ha.runtime;

import static org.apache.commons.lang3.StringUtils.trimToNull;

import java.time.Duration;

import com.github.sarxos.ha.api.BinarySensorDeviceClass;
import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.api.NumericMode;
import com.github.sarxos.ha.api.Reducer.When;
import com.github.sarxos.ha.api.SensorDeviceClass;
import com.github.sarxos.ha.api.StateClass;
import com.github.sarxos.ha.api.Transient;


/**
 * Static description of an entity. The extension creates it at build time from the entity
 * annotation, so nothing reads annotations at runtime. Attributes that do not apply to the entity
 * kind are {@code null}. Created with {@link #builder()}.
 *
 * @param device device the entity belongs to
 * @param id entity identifier, the field name in snake case
 * @param name human readable name visible in Home Assistant
 * @param kind kind of entity, decides the Home Assistant component
 * @param valueType type of the entity value
 * @param unit unit of measurement, for sensors and numbers
 * @param deviceClass Home Assistant device class, for sensors and binary sensors
 * @param stateClass Home Assistant state class, for sensors
 * @param icon icon in Home Assistant, for example {@code mdi:memory}, {@code null} for the default
 * @param min lowest accepted value, for numbers
 * @param max highest accepted value, for numbers
 * @param step step of the Home Assistant editor, for numbers
 * @param mode mode of the Home Assistant editor, for numbers
 * @param initial initial value declared in the annotation, for numbers
 * @param every period between samples of a sampling sensor method or a sampling entity,
 *            {@code null} for a field the device sets and a computed sensor
 * @param computed true for a sensor method with {@code @Computing}, which the framework
 *            calculates from other entities
 * @param reduction how the framework calls the reducer method, only for the state of a reducer
 * @param when the state of the reducer in which this entity is ON, only for an entity with
 *            {@link When}
 * @param persistent true for an entity that gets back its value from before a restart, see
 *            {@link #isPersistent()}
 */
public record EntityDescriptor(
	DeviceDescriptor device,
	String id,
	String name,
	EntityKind kind,
	Class<?> valueType,
	String unit,
	String deviceClass,
	String stateClass,
	String icon,
	Double min,
	Double max,
	Double step,
	String mode,
	Double initial,
	Duration every,
	boolean computed,
	Reduction reduction,
	Class<?> when,
	boolean persistent) {

	/**
	 * Starts a new descriptor with builder.
	 *
	 * @return Empty builder
	 */
	public static Builder builder() {
		return new Builder();
	}

	/**
	 * Returns the address of this entity.
	 *
	 * @return Device and entity identifiers
	 */
	public EntityAddress address() {
		return new EntityAddress(device.id(), id);
	}

	/**
	 * Returns the identifier of this entity in Home Assistant, for example
	 * {@code switch.beczkochron_01_pump}.
	 *
	 * @return Entity identifier in Home Assistant
	 * @see DeviceDescriptor#homeAssistantId(String, String)
	 */
	public String homeAssistantId() {
		final var component = kind.component();

		return device.homeAssistantId(component, id);
	}

	/**
	 * Indicates whether the framework samples this entity every period: it calls a sensor method,
	 * or applies the {@code Source} of a sampling entity to its source bean.
	 *
	 * @return True for a sampling sensor method and a sampling entity, false for a field the device
	 *         sets and a computed sensor
	 */
	public boolean isSampling() {
		return every != null;
	}

	/**
	 * Indicates whether the framework calculates the value of this entity from other entities.
	 *
	 * @return True for a sensor method with {@code @Computing}, false for a field and a sampling sensor
	 *         method
	 */
	public boolean isComputed() {
		return computed;
	}

	/**
	 * Indicates whether this entity is the state of a reducer.
	 *
	 * @return True for a method with {@code @Reducer}
	 */
	public boolean isReducer() {
		return reduction != null;
	}

	/**
	 * Indicates whether this entity shows a state of the reducer of its device.
	 *
	 * @return True for an entity with {@code @When}
	 */
	public boolean hasWhen() {
		return when != null;
	}

	/**
	 * Indicates whether this entity gets back its value from before a restart, for example from the
	 * state that the MQTT broker retains. An entity that a human sets is persistent by default. A
	 * switch that drives hardware opts out with {@link Transient}. A switch with {@link When} is
	 * never persistent, because its value comes from the state of the reducer. That state is
	 * persistent, unless all its states have {@link Transient}.
	 *
	 * @return True when the entity gets back its value after a restart
	 */
	public boolean isPersistent() {
		return persistent;
	}

	/**
	 * Returns the value of an entity with {@code @When} in a state of the reducer.
	 *
	 * @param state the state of the reducer
	 * @return True when the state is an instance of the class in {@code @When}
	 */
	public boolean isOnIn(final Object state) {
		return when.isInstance(state);
	}

	/**
	 * Builder of {@link EntityDescriptor}. Converts annotation values to their Home Assistant form.
	 * Blank units and "none" constants become {@code null}, enum constants become lower case.
	 */
	public static final class Builder {

		private DeviceDescriptor device;
		private String id;
		private String name;
		private EntityKind kind;
		private Class<?> valueType;
		private String unit;
		private String deviceClass;
		private String stateClass;
		private String icon;
		private Double min;
		private Double max;
		private Double step;
		private String mode;
		private Double initial;
		private Duration every;
		private boolean computed;
		private Reduction reduction;
		private Class<?> when;
		private boolean persistent;

		private Builder() {
			// Created only by EntityDescriptor.builder().
		}

		/**
		 * Sets the device the entity belongs to.
		 *
		 * @param device the device
		 * @return This builder
		 */
		public Builder device(final DeviceDescriptor device) {
			this.device = device;
			return this;
		}

		/**
		 * Sets the entity identifier.
		 *
		 * @param id identifier in snake case
		 * @return This builder
		 */
		public Builder id(final String id) {
			this.id = id;
			return this;
		}

		/**
		 * Sets the human readable name.
		 *
		 * @param name the name visible in Home Assistant
		 * @return This builder
		 */
		public Builder name(final String name) {
			this.name = name;
			return this;
		}

		/**
		 * Sets the kind of entity.
		 *
		 * @param kind the kind
		 * @return This builder
		 */
		public Builder kind(final EntityKind kind) {
			this.kind = kind;
			return this;
		}

		/**
		 * Sets the type of the entity value.
		 *
		 * @param valueType the value type
		 * @return This builder
		 */
		public Builder valueType(final Class<?> valueType) {
			this.valueType = valueType;
			return this;
		}

		/**
		 * Sets the unit of measurement.
		 *
		 * @param unit the unit, blank means no unit
		 * @return This builder
		 */
		public Builder unit(final String unit) {
			this.unit = trimToNull(unit);
			return this;
		}

		/**
		 * Sets the device class of a sensor.
		 *
		 * @param deviceClass the device class, {@link SensorDeviceClass#NONE} omits it
		 * @return This builder
		 */
		public Builder deviceClass(final SensorDeviceClass deviceClass) {
			this.deviceClass = Names.lowerOrNull(deviceClass, SensorDeviceClass.NONE);
			return this;
		}

		/**
		 * Sets the device class of a binary sensor.
		 *
		 * @param deviceClass the device class, {@link BinarySensorDeviceClass#NONE} omits it
		 * @return This builder
		 */
		public Builder deviceClass(final BinarySensorDeviceClass deviceClass) {
			this.deviceClass = Names.lowerOrNull(deviceClass, BinarySensorDeviceClass.NONE);
			return this;
		}

		/**
		 * Sets the state class of a sensor.
		 *
		 * @param stateClass the state class, {@link StateClass#NONE} omits it
		 * @return This builder
		 */
		public Builder stateClass(final StateClass stateClass) {
			this.stateClass = Names.lowerOrNull(stateClass, StateClass.NONE);
			return this;
		}

		/**
		 * Sets the icon in Home Assistant.
		 *
		 * @param icon the icon, for example {@code mdi:memory}, blank means the default icon
		 * @return This builder
		 */
		public Builder icon(final String icon) {
			this.icon = trimToNull(icon);
			return this;
		}

		/**
		 * Sets the accepted range of a number.
		 *
		 * @param min lowest accepted value
		 * @param max highest accepted value
		 * @return This builder
		 */
		public Builder range(final double min, final double max) {
			this.min = min;
			this.max = max;
			return this;
		}

		/**
		 * Sets the step of the Home Assistant editor.
		 *
		 * @param step the step
		 * @return This builder
		 */
		public Builder step(final double step) {
			this.step = step;
			return this;
		}

		/**
		 * Sets the mode of the Home Assistant editor.
		 *
		 * @param mode the mode
		 * @return This builder
		 */
		public Builder mode(final NumericMode mode) {
			this.mode = Names.lower(mode);
			return this;
		}

		/**
		 * Sets the initial value of a number, as declared in the annotation.
		 *
		 * @param initial the initial value
		 * @return This builder
		 */
		public Builder initial(final double initial) {
			this.initial = initial;
			return this;
		}

		/**
		 * Sets the period between calls of a sensor method.
		 *
		 * @param every the period
		 * @return This builder
		 */
		public Builder every(final Duration every) {
			this.every = every;
			return this;
		}

		/**
		 * Marks a sensor method with {@code @Computing}, which the framework calculates from other
		 * entities.
		 *
		 * @param computed true for a computed sensor
		 * @return This builder
		 */
		public Builder computed(final boolean computed) {
			this.computed = computed;
			return this;
		}

		/**
		 * Sets how the framework calls the reducer method.
		 *
		 * @param reduction the initial state and the arguments of the method
		 * @return This builder
		 */
		public Builder reduction(final Reduction reduction) {
			this.reduction = reduction;
			return this;
		}

		/**
		 * Sets the state of the reducer in which the entity is ON.
		 *
		 * @param when the class in {@code @When}
		 * @return This builder
		 */
		public Builder when(final Class<?> when) {
			this.when = when;
			return this;
		}

		/**
		 * Marks an entity that gets back its value from before a restart.
		 *
		 * @param persistent true for a persistent entity
		 * @return This builder
		 */
		public Builder persistent(final boolean persistent) {
			this.persistent = persistent;
			return this;
		}

		/**
		 * Creates the descriptor.
		 *
		 * @return New descriptor
		 */
		public EntityDescriptor build() {
			return new EntityDescriptor(
				device, id, name, kind,
				valueType, unit,
				deviceClass, stateClass,
				icon,
				min, max,
				step,
				mode,
				initial,
				every,
				computed,
				reduction,
				when,
				persistent);
		}
	}
}
