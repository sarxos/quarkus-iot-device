package com.github.sarxos.ha.runtime;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.TimeService;


/**
 * Runtime implementation of {@link State}. All mutations run under the registry lock, so a device
 * behaves like a single logical thread and synchronous observers see a consistent state.
 * <p>
 * A read-only entity can be overridden (simulation). While overridden, {@link #get()} returns the
 * override, and values set by the application are kept aside without firing events.
 * <p>
 * Each {@link #get()} is recorded by {@link ReadTracker}, so a computed sensor knows what it reads.
 * Internal reads use {@link #effective()} and record nothing.
 *
 * @author Bartosz Firyn (sarxos)
 * @param <T> type of the entity value
 */
public final class EntityState<T> implements State<T> {

	private final EntityDescriptor descriptor;
	private final DeviceRegistry registry;
	private final ChangeBus bus;
	private final TimeService time;

	private volatile T value;
	private volatile T override;
	private volatile boolean overridden;
	private volatile Instant changedAt;

	EntityState(
		final EntityDescriptor descriptor,
		final T initial,
		final DeviceRegistry registry,
		final ChangeBus bus,
		final TimeService time) {

		this.descriptor = descriptor;
		this.registry = registry;
		this.bus = bus;
		this.time = time;
		this.value = initial;
		this.changedAt = time.now();
	}

	/**
	 * Returns the static description of this entity.
	 *
	 * @return Entity descriptor
	 */
	public EntityDescriptor descriptor() {
		return descriptor;
	}

	/**
	 * Returns the address of this entity.
	 *
	 * @return Device and entity identifiers
	 */
	public EntityAddress address() {
		return descriptor.address();
	}

	@Override
	public String id() {
		return descriptor.id();
	}

	@Override
	public T get() {

		ReadTracker.record(this);

		return effective();
	}

	@Override
	public void set(final T value) {
		update(value, Changed.INTERNAL);
	}

	@Override
	public Duration age() {
		return Duration.between(changedAt, time.now());
	}

	/**
	 * Tells whether the value is overridden.
	 *
	 * @return True while an override set with {@link #overrideRaw(Object, String)} is active
	 */
	public boolean overridden() {
		return overridden;
	}

	/**
	 * Sets a value on behalf of the given source. Fires {@link Changed} when the effective value
	 * changes.
	 *
	 * @param newValue the new value
	 * @param source who sets the value
	 */
	public void update(final T newValue, final String source) {
		registry.transaction(() -> assignAndFire(newValue, source));
	}

	/**
	 * Same as {@link #update(Object, String)}, for callers that do not know the value type.
	 *
	 * @param newValue the new value, must be of the entity value type
	 * @param source who sets the value
	 */
	@SuppressWarnings("unchecked")
	public void updateRaw(final Object newValue, final String source) {
		update((T) newValue, source);
	}

	/**
	 * Overrides the effective value until {@link #clearOverride(String)}.
	 *
	 * @param newValue the override, must be of the entity value type
	 * @param source who overrides the value
	 */
	@SuppressWarnings("unchecked")
	public void overrideRaw(final Object newValue, final String source) {
		registry.transaction(() -> overrideAndFire((T) newValue, source));
	}

	/**
	 * Removes an override. The last value set by the application becomes effective again.
	 *
	 * @param source who removes the override
	 */
	public void clearOverride(final String source) {
		registry.transaction(() -> clearOverrideAndFire(source));
	}

	/**
	 * Assigns a value without firing events. Used to try a command before validation.
	 *
	 * @param newValue the value, must be of the entity value type
	 */
	@SuppressWarnings("unchecked")
	void assignRaw(final Object newValue) {
		this.value = (T) newValue;
	}

	/**
	 * Fires {@link Changed} for a value assigned earlier with {@link #assignRaw(Object)}.
	 *
	 * @param oldValue the effective value before the assignment
	 * @param source who assigned the value
	 */
	@SuppressWarnings("unchecked")
	void commit(final Object oldValue, final String source) {
		fireIfChanged((T) oldValue, source);
	}

	/**
	 * Returns the value seen by the application, without recording a read.
	 *
	 * @return The override while overridden, otherwise the value
	 */
	private T effective() {

		if (overridden) {
			return override;
		}

		return value;
	}

	private void assignAndFire(final T newValue, final String source) {

		final var oldValue = effective();

		this.value = newValue;

		fireIfChanged(oldValue, source);
	}

	private void overrideAndFire(final T newValue, final String source) {

		final var oldValue = effective();

		this.override = newValue;
		this.overridden = true;

		fireIfChanged(oldValue, source);
	}

	private void clearOverrideAndFire(final String source) {

		final var oldValue = effective();

		this.override = null;
		this.overridden = false;

		fireIfChanged(oldValue, source);
	}

	private void fireIfChanged(final T oldValue, final String source) {

		final var newValue = effective();

		if (Objects.equals(oldValue, newValue)) {
			return;
		}

		changedAt = time.now();

		registry.changed(this);

		final var deviceId = descriptor
			.device()
			.id();
		final var change = new Changed<T>(deviceId, id(), oldValue, newValue, changedAt, source);

		bus.fire(change, descriptor.valueType());
	}

	@Override
	public String toString() {
		return address() + "=" + Values.format(effective());
	}
}
