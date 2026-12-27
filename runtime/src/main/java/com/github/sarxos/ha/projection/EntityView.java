package com.github.sarxos.ha.projection;

import java.time.Duration;
import java.util.List;

import com.github.sarxos.ha.runtime.EntityDescriptor;
import com.github.sarxos.ha.runtime.EntityState;
import com.github.sarxos.ha.runtime.Values;


/**
 * Read-only view of one entity, with its description from the model and its current state. All
 * projections read entities through this view - the WebSocket snapshot and the JSON-RPC methods of
 * dev mode. So a new attribute of an entity goes to one place, not to a copy in each transport.
 * <p>
 * JSON-RPC sends this record as it is, and its JSON names are the component names. AI agents read
 * them through Dev MCP.
 * Attributes that do not apply to the entity kind are {@code null}. Created with
 * {@link #of(EntityState)} or {@link #builder()}.
 *
 * @param id entity identifier
 * @param homeAssistantId entity identifier in Home Assistant, for example {@code switch.tank_pump}
 * @param name human readable name
 * @param kind Home Assistant component, for example {@code switch}
 * @param writable whether Home Assistant may change the value
 * @param valueType simple name of the value type, for example {@code Double}
 * @param states names of the states of a reducer, {@code null} for any other entity
 * @param unit unit of measurement, {@code null} when absent
 * @param deviceClass Home Assistant device class, {@code null} when absent
 * @param stateClass Home Assistant state class, {@code null} when absent
 * @param min lowest accepted value of a number, {@code null} otherwise
 * @param max highest accepted value of a number, {@code null} otherwise
 * @param step step of a number, {@code null} otherwise
 * @param every period of a sampling sensor method or a sampling entity, for example {@code 30s},
 *            {@code null} for a field the device sets and a computed sensor
 * @param computed whether the framework calculates the value from other entities
 * @param value current value, {@code null} when there is no value yet
 * @param overridden whether the value is overridden
 */
public record EntityView(
	String id,
	String homeAssistantId,
	String name,
	String kind,
	boolean writable,
	String valueType,
	List<String> states,
	String unit,
	String deviceClass,
	String stateClass,
	Double min,
	Double max,
	Double step,
	String every,
	boolean computed,
	Object value,
	boolean overridden) {

	/**
	 * Nanoseconds in one millisecond.
	 */
	private static final long NANOS_IN_MILLI = 1_000_000;

	/**
	 * Milliseconds in one second.
	 */
	private static final long MILLIS_IN_SECOND = 1000;

	/**
	 * Seconds in one minute.
	 */
	private static final long SECONDS_IN_MINUTE = 60;

	/**
	 * Starts a new view with builder.
	 *
	 * @return Empty builder
	 */
	public static Builder builder() {
		return new Builder();
	}

	/**
	 * Makes the view of an entity from its state. The view is a snapshot - a later change of the
	 * value does not change it.
	 *
	 * @param state the entity state
	 * @return View of the entity
	 */
	public static EntityView of(final EntityState<?> state) {

		final var descriptor = state.descriptor();
		final var kind = descriptor.kind();
		final var id = descriptor.id();
		final var homeAssistantId = descriptor.homeAssistantId();
		final var name = descriptor.name();
		final var component = kind.component();
		final var writable = kind.writable();
		final var valueType = descriptor
			.valueType()
			.getSimpleName();
		final var states = states(descriptor);
		final var unit = descriptor.unit();
		final var deviceClass = descriptor.deviceClass();
		final var stateClass = descriptor.stateClass();
		final var min = descriptor.min();
		final var max = descriptor.max();
		final var step = descriptor.step();
		final var every = every(descriptor.every());
		final var computed = descriptor.isComputed();
		final var value = Values.visible(state.get());
		final var overridden = state.overridden();

		return builder()
			.id(id)
			.homeAssistantId(homeAssistantId)
			.name(name)
			.kind(component)
			.writable(writable)
			.valueType(valueType)
			.states(states)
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
	 * Lists the values that the state of a reducer can have.
	 *
	 * @param descriptor the entity descriptor
	 * @return Names of the states, {@code null} for an entity that is not the state of a reducer
	 */
	private static List<String> states(final EntityDescriptor descriptor) {
		if (descriptor.isReducer()) {
			return descriptor
				.reduction()
				.stateNames();
		} else {
			return null;
		}
	}

	/**
	 * Formats the period of a sampling sensor method or a sampling entity, for example
	 * {@code 500ms}, {@code 30s} or {@code 5m}. The format uses the largest unit that gives a whole
	 * number - minutes, then seconds, then milliseconds. A period that is not a whole number of
	 * milliseconds, for example {@code PT0.0005S}, is shown in nanoseconds.
	 *
	 * @param every the period, {@code null} for an entity without a period
	 * @return Formatted period, {@code null} for an entity without a period, so a UI leaves the
	 *         cell empty
	 */
	private static String every(final Duration every) {

		if (every == null) {
			return null;
		}

		final var nanos = every.toNanos();
		final var millis = every.toMillis();
		final var partOfMilli = nanos % NANOS_IN_MILLI != 0;
		final var partOfSecond = millis % MILLIS_IN_SECOND != 0;

		if (partOfMilli) {
			return nanos + "ns";
		}
		if (partOfSecond) {
			return millis + "ms";
		}

		final var seconds = every.toSeconds();
		final var minutes = every.toMinutes();
		final var wholeMinutes = seconds % SECONDS_IN_MINUTE == 0;

		if (wholeMinutes) {
			return minutes + "m";
		}

		return seconds + "s";
	}

	/**
	 * Builder of {@link EntityView}. Unset attributes stay {@code null} or {@code false}.
	 */
	public static final class Builder {

		private String id;
		private String homeAssistantId;
		private String name;
		private String kind;
		private boolean writable;
		private String valueType;
		private List<String> states;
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
			// Created only by EntityView.builder().
		}

		/**
		 * Sets the entity identifier.
		 *
		 * @param id the identifier
		 * @return This builder
		 */
		public Builder id(final String id) {
			this.id = id;
			return this;
		}

		/**
		 * Sets the entity identifier in Home Assistant.
		 *
		 * @param homeAssistantId the identifier, for example {@code switch.tank_pump}
		 * @return This builder
		 */
		public Builder homeAssistantId(final String homeAssistantId) {
			this.homeAssistantId = homeAssistantId;
			return this;
		}

		/**
		 * Sets the human readable name.
		 *
		 * @param name the name
		 * @return This builder
		 */
		public Builder name(final String name) {
			this.name = name;
			return this;
		}

		/**
		 * Sets the Home Assistant component.
		 *
		 * @param kind the component, for example {@code switch}
		 * @return This builder
		 */
		public Builder kind(final String kind) {
			this.kind = kind;
			return this;
		}

		/**
		 * Sets whether Home Assistant may change the value.
		 *
		 * @param writable true for a switch or a number
		 * @return This builder
		 */
		public Builder writable(final boolean writable) {
			this.writable = writable;
			return this;
		}

		/**
		 * Sets the simple name of the value type.
		 *
		 * @param valueType the name, for example {@code Double}
		 * @return This builder
		 */
		public Builder valueType(final String valueType) {
			this.valueType = valueType;
			return this;
		}

		/**
		 * Sets the names of the states of a reducer.
		 *
		 * @param states the names, {@code null} for an entity that is not the state of a reducer
		 * @return This builder
		 */
		public Builder states(final List<String> states) {
			this.states = states;
			return this;
		}

		/**
		 * Sets the unit of measurement.
		 *
		 * @param unit the unit, may be {@code null}
		 * @return This builder
		 */
		public Builder unit(final String unit) {
			this.unit = unit;
			return this;
		}

		/**
		 * Sets the Home Assistant device class.
		 *
		 * @param deviceClass the device class, may be {@code null}
		 * @return This builder
		 */
		public Builder deviceClass(final String deviceClass) {
			this.deviceClass = deviceClass;
			return this;
		}

		/**
		 * Sets the Home Assistant state class.
		 *
		 * @param stateClass the state class, may be {@code null}
		 * @return This builder
		 */
		public Builder stateClass(final String stateClass) {
			this.stateClass = stateClass;
			return this;
		}

		/**
		 * Sets the lowest accepted value of a number.
		 *
		 * @param min the lowest value, may be {@code null}
		 * @return This builder
		 */
		public Builder min(final Double min) {
			this.min = min;
			return this;
		}

		/**
		 * Sets the highest accepted value of a number.
		 *
		 * @param max the highest value, may be {@code null}
		 * @return This builder
		 */
		public Builder max(final Double max) {
			this.max = max;
			return this;
		}

		/**
		 * Sets the step of a number.
		 *
		 * @param step the step, may be {@code null}
		 * @return This builder
		 */
		public Builder step(final Double step) {
			this.step = step;
			return this;
		}

		/**
		 * Sets the formatted sampling period.
		 *
		 * @param every the period, for example {@code 30s}, may be {@code null}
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
		 * @param value the value, may be {@code null}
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
		 * Creates the view.
		 *
		 * @return New view
		 */
		public EntityView build() {
			return new EntityView(
				id, homeAssistantId,
				name, kind, writable,
				valueType, states, unit,
				deviceClass, stateClass,
				min, max, step,
				every, computed,
				value, overridden);
		}
	}
}
