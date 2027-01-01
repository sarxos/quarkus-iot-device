package com.github.sarxos.ha.runtime;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.TimeService;

import io.quarkus.logging.Log;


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

	/**
	 * Reads the source of the entity again and sets the result. It gives the error when the read
	 * failed. Only a sampling entity and a sampling sensor method have a source, other entities do
	 * nothing here.
	 */
	private volatile Supplier<Optional<Throwable>> source = Optional::empty;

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
	 * Sets how the entity reads its source. The sampler calls it once, before it registers the
	 * entity.
	 *
	 * @param source the action that reads the source and sets the result on this state
	 */
	void resampleWith(final Supplier<Optional<Throwable>> source) {
		this.source = source;
	}

	/**
	 * Reads the source of the entity now and sets the result, without waiting for the tick of the
	 * entity. The start of the device needs it ({@link Initializing}), and the release of an
	 * override ({@link #clearOverride(String)}). An entity without a source does nothing.
	 *
	 * @return The error of the read, empty when the read ended without an error
	 */
	Optional<Throwable> resample() {
		return source.get();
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

	/**
	 * Returns the effective value without recording a read. A sensor method that calls itself in
	 * its body gets the previous value this way, and the read is not a dependency of the sensor.
	 *
	 * @return Current value, or {@code null} when not known yet
	 */
	T peek() {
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
	 * Indicates whether the value is overridden.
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
	 * @throws IllegalStateException when a computed sensor computes its value now, or when the
	 *             entity shows the state of a reducer
	 */
	public void update(final T newValue, final String source) {

		checkNotTracking();
		checkNotProjection();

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
	 * @throws IllegalStateException when a computed sensor computes its value now
	 */
	@SuppressWarnings("unchecked")
	public void overrideRaw(final Object newValue, final String source) {

		checkNotTracking();

		registry.transaction(() -> overrideAndFire((T) newValue, source));
	}

	/**
	 * Removes an override. The last value set by the application becomes effective again. A
	 * sampling entity and a sampling sensor method read their source first, so the value after the
	 * release is fresh.
	 *
	 * @param source who removes the override
	 * @throws IllegalStateException when a computed sensor computes its value now
	 */
	public void clearOverride(final String source) {

		checkNotTracking();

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
	 * Sets the value that the dependency graph computed for this node. Fires {@link Changed} when
	 * the effective value changes. Only the graph calls it, so an entity with {@code @When} gets
	 * its value only from the state of the reducer.
	 *
	 * @param newValue the computed value, must be of the entity value type
	 */
	@SuppressWarnings("unchecked")
	void updateComputed(final Object newValue) {

		checkNotTracking();

		registry.transaction(() -> assignAndFire((T) newValue, Changed.INTERNAL));
	}

	/**
	 * Rejects a change of an entity with {@code @When} from the code of the device. The entity
	 * shows the state of the reducer, and the graph sets it again only when that state changes. A
	 * value set from the code would stay until then, and the reducer would not know about it. A
	 * command to the entity goes through the trial of the command instead, so the reducer decides.
	 *
	 * @throws IllegalStateException when the entity shows the state of a reducer
	 */
	private void checkNotProjection() {

		if (!descriptor.hasWhen()) {
			return;
		}

		throw new IllegalStateException("""
			Entity %s shows the state of the reducer (@When), so only the reducer sets it. \
			Change the inputs of the reducer instead, and let the reducer change its state."""
			.formatted(address()));
	}

	/**
	 * Rejects a change made by a computed sensor method. The method must only read entities. A
	 * change from it would happen in the middle of a recomputation, and the framework would not
	 * know which sensor caused it.
	 *
	 * @throws IllegalStateException when a computed sensor computes its value now
	 */
	private void checkNotTracking() {

		if (!ReadTracker.isTracking()) {
			return;
		}

		throw new IllegalStateException("""
			Entity %s cannot change while a computed sensor computes its value. \
			A computed sensor method must only read entities. Change the entity \
			in an observer or in other code of the device.""".formatted(address()));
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
		final var wasOverridden = overridden;

		this.override = newValue;
		this.overridden = true;

		fireOverride(oldValue, wasOverridden, source);
	}

	private void clearOverrideAndFire(final String source) {

		// While overridden, the sampler keeps reading the source, but the last reading can be a
		// whole period old, and the value of an entity that was never read is null. A fresh
		// reading before the release shows the real value at once. The reading itself fires no
		// event, because the override still hides it.

		if (overridden) {
			resample().ifPresent(this::warnStale);
		}

		final var oldValue = effective();
		final var wasOverridden = overridden;

		this.override = null;
		this.overridden = false;

		fireOverride(oldValue, wasOverridden, source);
	}

	/**
	 * Warns that the read before the release of an override failed, so the value after the release
	 * can be old.
	 *
	 * @param error the error of the read
	 */
	private void warnStale(final Throwable error) {
		Log.warnf(error, "Sampling of %s failed, the value stays %s", address(), value);
	}

	/**
	 * Reports an override that started or ended. {@link Changed} is enough when the value
	 * changed too, because observers can read the override from this state.
	 */
	private void fireOverride(final T oldValue, final boolean wasOverridden, final String source) {

		final var isValueSame = Objects.equals(oldValue, effective());
		final var isOverrideSame = wasOverridden == overridden;

		if (!isValueSame) {
			fireIfChanged(oldValue, source);
			return;
		}
		if (!isOverrideSame) {
			bus.fire(new OverrideChangedEvent(address(), source));
		}
	}

	private void fireIfChanged(final T oldValue, final String source) {

		final var newValue = effective();

		if (Objects.equals(oldValue, newValue)) {
			return;
		}

		changedAt = time.now();

		registry.changed(this);

		// The device is not ready yet, so its observers must not run. Or it has just got ready, and
		// an earlier change of this entity still waits. The registry keeps the change and calls
		// fireHeld() when it is time.

		if (registry.hold(this, oldValue, source)) {
			return;
		}

		fire(oldValue, source);
	}

	/**
	 * Fires {@link Changed} for a change that the registry held while the device was not ready. The
	 * value could change many times since then, and it could also go back to the old one. Then
	 * nothing changed for the observers, so there is no event.
	 *
	 * @param oldValue the effective value before the first change that was held
	 * @param source who made the last change
	 */
	@SuppressWarnings("unchecked")
	void fireHeld(final Object oldValue, final String source) {

		final var isSame = Objects.equals(oldValue, effective());

		if (!isSame) {
			fire((T) oldValue, source);
		}
	}

	/**
	 * Fires {@link Changed} from the old value to the current one.
	 *
	 * @param oldValue the effective value before the change
	 * @param source who changed the value
	 */
	private void fire(final T oldValue, final String source) {

		final var newValue = effective();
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
