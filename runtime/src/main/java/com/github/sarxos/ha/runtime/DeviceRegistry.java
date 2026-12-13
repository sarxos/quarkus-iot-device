package com.github.sarxos.ha.runtime;

import static com.github.sarxos.ha.utils.EntityUtils.isNumericEntity;
import static com.github.sarxos.ha.utils.EntityUtils.isWritableEntity;
import static java.util.stream.Collectors.joining;
import static java.util.stream.Collectors.toSet;
import static org.apache.commons.lang3.StringUtils.isBlank;

import java.time.Duration;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import org.apache.commons.lang3.Range;
import org.apache.commons.lang3.concurrent.locks.LockingVisitors;
import org.apache.commons.lang3.concurrent.locks.LockingVisitors.ReentrantLockVisitor;
import org.apache.commons.lang3.exception.ExceptionUtils;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.api.Tick;
import com.github.sarxos.ha.api.TimeService;

import io.quarkus.arc.Arc;
import io.quarkus.arc.ClientProxy;
import io.quarkus.logging.Log;
import io.quarkus.runtime.StartupEvent;
import jakarta.annotation.Priority;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.ValidationException;
import jakarta.validation.Validator;


/**
 * Registry of all devices and entities, and the single entry point for commands from every
 * transport. Commands are parsed, range checked and validated with Bean Validation against the
 * whole device before they take effect.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
public class DeviceRegistry {

	/**
	 * Startup priority of validation. Devices start earlier, transports announce later.
	 */
	public static final int VALIDATION_PRIORITY = 3000;

	/**
	 * Source of values restored from the broker after start.
	 */
	public static final String RESTORE = "restore";

	private final ReentrantLockVisitor<Model> model = LockingVisitors.reentrantLockVisitor(new Model());

	/**
	 * Dependencies of computed sensors. Accessed only under the registry lock.
	 */
	private final DependencyGraph graph = new DependencyGraph();

	/**
	 * How many transactions are open on the thread that holds the lock. Zero when no transaction
	 * is open. Accessed only under the registry lock.
	 */
	private int depth;

	/**
	 * Command buffers by device identifier. While a device has a buffer, its commands wait in it.
	 */
	private final Map<String, CommandBuffer> buffers = new ConcurrentHashMap<>();

	/**
	 * True when all startup observers have run. Before that a loop of computed sensors fails the
	 * start. After that it is only logged, so the transports and the scheduler continue to work.
	 */
	private volatile boolean started;

	@Inject
	Validator validator;

	@Inject
	HaConfig config;

	@Inject
	TimeService time;

	/**
	 * Runs the action as one transaction under the registry lock. Ticks, commands and value changes
	 * never interleave. All writes in the action are grouped - when the outermost transaction ends,
	 * each computed sensor that read a changed entity is computed again, but only once.
	 *
	 * @param action the action to run
	 */
	public void transaction(final Runnable action) {
		write(m -> {
			action.run();
			return null;
		});
	}

	/**
	 * Returns all registered devices.
	 *
	 * @return Devices in registration order
	 */
	public List<DeviceDescriptor> devices() {
		return model.applyReadLocked(Model::allDevices);
	}

	/**
	 * Returns all registered entities.
	 *
	 * @return Entities of all devices, in registration order
	 */
	public List<EntityState<?>> entities() {
		return model.applyReadLocked(Model::allEntities);
	}

	/**
	 * Returns the entities of one device.
	 *
	 * @param deviceId device identifier
	 * @return Entities of the device, empty for an unknown device
	 */
	public List<EntityState<?>> entities(final String deviceId) {
		return model.applyReadLocked(m -> m.entitiesOf(deviceId));
	}

	/**
	 * Finds an entity.
	 *
	 * @param address entity address, its device may be {@code null} when the entity is unique
	 * @return The entity, or empty when not found or not unique
	 */
	public Optional<EntityState<?>> find(final EntityAddress address) {
		return model.applyReadLocked(m -> m.find(address));
	}

	/**
	 * Applies a command from a transport. When the device of the entity has a
	 * {@link CommandBuffer}, the command waits in it, and takes effect when the buffer is flushed.
	 * <p>
	 * Do not call it inside a transaction. The buffer is checked before the registry lock is
	 * taken, so that a flush on another thread and this command never wait for each other.
	 *
	 * @param address entity address, its device may be {@code null} when the entity is unique
	 * @param raw value in wire format, for example {@code ON} or {@code 42.5}
	 * @param source transport identifier, becomes {@link Changed#source()}
	 * @return Accepted, rejected with a reason, or queued
	 */
	public CommandResult command(final EntityAddress address, final String raw, final String source) {

		final var buffer = bufferOf(address);

		if (buffer.isPresent() && buffer.get().offer(address, raw, source)) {
			Log.debugf("Command %s=%s from %s waits until the device is ready",
				address, raw, source);
			return CommandResult.queued();
		}

		return execute(address, raw, source);
	}

	/**
	 * Makes the commands of a device wait in a buffer, until the buffer is flushed or closed. Use
	 * it when the device is not ready yet, for example while it restores its values after a
	 * restart. When the device already has a buffer, that buffer is returned.
	 *
	 * @param deviceId device identifier
	 * @param timeout how long the commands wait at most - at this time the registry flushes the
	 *        buffer, also when nobody closed it
	 * @return The buffer, close it when the device is ready
	 */
	public CommandBuffer bufferCommands(final String deviceId, final Duration timeout) {

		final var deadline = time.plus(timeout);

		return buffers.computeIfAbsent(deviceId, id -> new CommandBuffer(this, id, deadline));
	}

	/**
	 * Returns the command buffer of a device. Null fits try-with-resources, which closes only a
	 * resource that is not null.
	 *
	 * @param deviceId device identifier
	 * @return The buffer, or null when the commands of the device do not wait
	 */
	public CommandBuffer findCommandBuffer(final String deviceId) {
		return buffers.get(deviceId);
	}

	/**
	 * Applies a command at once, without the buffer. Used for new commands of devices without a
	 * buffer, and by {@link CommandBuffer#flush()} for the commands that waited.
	 *
	 * @param address entity address, its device may be {@code null} when the entity is unique
	 * @param raw value in wire format
	 * @param source transport identifier
	 * @return Accepted or rejected with a reason
	 */
	CommandResult execute(final EntityAddress address, final String raw, final String source) {

		final var result = write(m -> dispatch(address, raw, source));

		if (result instanceof CommandResult.Rejected rejected) {
			Log.warnf("Command %s=%s from %s rejected: %s", address, raw, source, rejected.reason());
		}

		return result;
	}

	/**
	 * Restores values retained by the broker, all together. Each value is parsed and range checked
	 * alone. Then all values are assigned, and each device is validated once. One value alone can
	 * break a rule of the device that all values together keep, for example an eco temperature
	 * above the initial comfort temperature. Thus all values take effect, or none of them does.
	 * Observers get {@link Changed} only after all values are assigned, so they never see a mix of
	 * restored and initial values.
	 *
	 * @param values values in wire format by entity, usually all entities of one device
	 * @return Accepted when all values took effect, rejected with a reason when none did
	 */
	public CommandResult restore(final Map<EntityState<?>, String> values) {
		return write(m -> restoreValues(values));
	}

	/**
	 * Removes a buffer that the flush emptied. Later commands of its device take effect at once.
	 *
	 * @param buffer the buffer
	 */
	void removeBuffer(final CommandBuffer buffer) {
		buffers.remove(buffer.deviceId(), buffer);
	}

	/**
	 * Flushes the buffers whose deadline has passed. This happens when nobody closed the buffer,
	 * for example because the broker did not send all retained values.
	 *
	 * @param tick the tick
	 */
	void onTick(@Observes final Tick tick) {

		final var at = tick.at();
		final var expired = buffers
			.values()
			.stream()
			.filter(buffer -> buffer.isExpired(at))
			.toList();

		expired.forEach(this::flushExpired);
	}

	/**
	 * Registers a new entity, and its device when it is the first entity of the device.
	 *
	 * @param state the entity
	 * @throws IllegalStateException when the device already has an entity with the same identifier
	 */
	void register(final EntityState<?> state) {

		write(m -> {
			m.add(state);
			return null;
		});

		Log.debugf("Registered entity %s (%s)", state.address(), state.descriptor().kind());
	}

	/**
	 * Adds a computed sensor. It is computed for the first time at the end of the outermost
	 * transaction, and again after each change of an entity it reads.
	 *
	 * @param sensor the registered state of the computed sensor
	 * @param evaluation computes the sensor
	 */
	void compute(final EntityState<?> sensor, final DependencyGraph.Evaluation evaluation) {
		write(m -> {
			graph.add(sensor, evaluation);
			return null;
		});
	}

	/**
	 * Marks dirty the computed sensors that read the entity. Called by the entity when its
	 * effective value changes, always under the registry lock.
	 *
	 * @param state the entity whose value changed
	 */
	void changed(final EntityState<?> state) {
		graph.changed(state);
	}

	/**
	 * Runs a transaction under the registry lock. Transactions can be nested. Only the outermost
	 * one computes the dirty sensors, when its action ends without an exception. The computation
	 * runs as a nested transaction, so the values it sets do not start a second computation.
	 * Sensors that become dirty during the computation are computed in the next round. The number
	 * of rounds has a limit, see {@link #settle()}.
	 *
	 * @param <R> type of the result
	 * @param action the action to run on the model
	 * @return The result of the action
	 */
	private <R> R write(final Function<Model, R> action) {
		return model.applyWriteLocked(m -> {

			final var outermost = depth == 0;

			depth++;

			try {

				final var result = action.apply(m);

				if (outermost) {
					settle();
				}

				return result;

			} finally {
				depth--;
			}
		});
	}

	/**
	 * Computes the dirty sensors until nothing is dirty. When the sensors are still dirty after
	 * {@code ha.computed.max-rounds} rounds, there is a loop, and the computation stops. The
	 * changes of the transaction stay.
	 */
	private void settle() {

		final var limit = config
			.computed()
			.maxRounds();

		for (var round = 0; !graph.isSettled(); round++) {

			if (round == limit) {
				stopLoop(limit);
				return;
			}

			graph.recompute();
		}
	}

	/**
	 * Stops a loop of computed sensors. The dirty sensors keep the values of the last round.
	 * Before the end of the start, the loop is an error in the device model, so it fails the
	 * start. After the start, the loop is only logged. An exception would go to the code that
	 * changed an entity, for example a transport or the scheduler, and could stop it.
	 *
	 * @param limit the max number of rounds
	 * @throws IllegalStateException when the application did not start yet
	 */
	private void stopLoop(final int limit) {

		final var sensors = graph
			.clearDirty()
			.stream()
			.map(EntityState::address)
			.map(EntityAddress::toString)
			.collect(joining(", "));

		final var message = """
			Computed sensors %s still change after %s rounds of computation. \
			An observer of a computed sensor probably changes an entity that the sensor reads. \
			Remove this loop, or set a larger ha.computed.max-rounds when the chain \
			is long but has an end.""".formatted(sensors, limit);

		if (!started) {
			throw new IllegalStateException(message);
		}

		Log.error(message);
	}

	/**
	 * Marks the end of the start. Priority {@code Integer.MAX_VALUE} makes this observer the last
	 * at startup, after the registration of the computed sensors and the validation.
	 *
	 * @param event the startup event
	 */
	void onStarted(@Observes @Priority(Integer.MAX_VALUE) final StartupEvent event) {
		started = true;
	}

	/**
	 * Fails the start when initial or configured values break the device constraints.
	 *
	 * @param event the startup event
	 */
	void validateOnStart(@Observes @Priority(VALIDATION_PRIORITY) final StartupEvent event) {
		transaction(this::validateDevices);
	}

	private void validateDevices() {
		devices().forEach(this::validateDevice);
	}

	private void validateDevice(final DeviceDescriptor device) {

		final var violations = validate(device);

		if (!violations.isEmpty()) {
			throw new IllegalStateException("Device " + device.id() + " is invalid: " + messages(violations));
		}

		final var entityIds = entities(device.id())
			.stream()
			.map(EntityState::id)
			.toList();

		Log.infof("Device %s ready with entities %s", device.id(), entityIds);
	}

	/**
	 * Flushes a buffer at its deadline, with a warning. Runs inside the tick transaction, so the
	 * commands of the buffer take effect as nested transactions of the tick.
	 */
	private void flushExpired(final CommandBuffer buffer) {

		Log.warnf("""
			Commands of device %s waited until the timeout, because the device did not get ready. \
			The commands take effect now.""", buffer.deviceId());

		buffer.flush();
	}

	/**
	 * Finds the buffer of the device of the entity. The address may have no device, when the entity
	 * is unique, so the device is taken from the entity.
	 */
	private Optional<CommandBuffer> bufferOf(final EntityAddress address) {

		if (buffers.isEmpty()) {
			return Optional.empty();
		}

		return find(address)
			.map(EntityState::address)
			.map(EntityAddress::device)
			.map(buffers::get);
	}

	private CommandResult dispatch(final EntityAddress address, final String raw, final String source) {

		final var found = find(address);

		if (found.isEmpty()) {
			return CommandResult.rejected("Unknown entity " + address);
		}

		final var state = found.get();

		if (isWritableEntity(state)) {
			return apply(state, raw, source);
		}
		if (overridesEnabled()) {
			return override(state, raw, source);
		}

		return CommandResult.rejected("Entity " + state.id() + " is read-only");
	}

	private CommandResult restoreValues(final Map<EntityState<?>, String> values) {

		final var parsed = new LinkedHashMap<EntityState<?>, Object>();

		for (final var entry : values.entrySet()) {

			final var state = entry.getKey();
			final var raw = entry.getValue();

			if (!isWritableEntity(state)) {
				return CommandResult.rejected("Entity %s is read-only".formatted(state.id()));
			}

			try {
				parsed.put(state, parse(state.descriptor(), raw));
			} catch (final IllegalArgumentException e) {
				return CommandResult.rejected("%s - %s".formatted(state.id(), e.getMessage()));
			}
		}

		return assignValidated(parsed, RESTORE);
	}

	private CommandResult apply(final EntityState<?> state, final String raw, final String source) {

		final Object value;

		try {
			value = parse(state.descriptor(), raw);
		} catch (final IllegalArgumentException e) {
			return CommandResult.rejected(e.getMessage());
		}

		final var values = Map.<EntityState<?>, Object> of(state, value);

		return assignValidated(values, source);
	}

	/**
	 * Assigns the values, validates each device once, and either commits all values or reverts
	 * all of them. The old values are kept in a {@link LinkedHashMap}, because an entity may have
	 * no value yet, and the commits go in the order of the given values.
	 */
	private CommandResult assignValidated(
		final Map<EntityState<?>, Object> values,
		final String source) {

		final var oldValues = new LinkedHashMap<EntityState<?>, Object>();

		values.forEach((state, value) -> {
			oldValues.put(state, state.get());
			state.assignRaw(value);
		});

		final Set<ConstraintViolation<Object>> violations;

		try {
			violations = validateDevicesOf(values.keySet());
		} catch (final RuntimeException e) {
			// The validation itself failed, so the values are not committed. They must not stay
			// in the entities without a commit and without a Changed event.
			oldValues.forEach(EntityState::assignRaw);
			throw e;
		}

		if (!violations.isEmpty()) {
			oldValues.forEach(EntityState::assignRaw);
			return CommandResult.rejected(messages(violations));
		}

		oldValues.forEach((state, oldValue) -> state.commit(oldValue, source));

		return CommandResult.accepted();
	}

	/**
	 * Validates each device of the entities once.
	 *
	 * @param entities the entities, from one or more devices
	 * @return Violations of all devices, empty when all devices are valid
	 */
	private Set<ConstraintViolation<Object>> validateDevicesOf(
		final Collection<EntityState<?>> entities) {
		return entities
			.stream()
			.map(EntityState::descriptor)
			.map(EntityDescriptor::device)
			.distinct()
			.map(this::validate)
			.flatMap(Set::stream)
			.collect(toSet());
	}

	/**
	 * Parses a value in wire format, and checks the range when the entity is a number.
	 *
	 * @throws IllegalArgumentException when the value has a wrong format or is outside the range
	 */
	private static Object parse(final EntityDescriptor descriptor, final String raw) {

		final var value = Values.parse(raw, descriptor.valueType());

		if (isOutOfRange(descriptor, value)) {

			final var id = descriptor.id();
			final var range = rangeOf(descriptor);
			final var message = "Value %s of %s is outside range %s".formatted(raw, id, range);

			throw new IllegalArgumentException(message);
		}

		return value;
	}

	private CommandResult override(final EntityState<?> state, final String raw, final String source) {

		if (isBlank(raw)) {
			state.clearOverride(source);
			return CommandResult.accepted();
		}

		final var valueType = state
			.descriptor()
			.valueType();

		try {
			state.overrideRaw(Values.parse(raw, valueType), source);
		} catch (final IllegalArgumentException e) {
			return CommandResult.rejected(e.getMessage());
		}

		return CommandResult.accepted();
	}

	private boolean overridesEnabled() {
		return config
			.overrides()
			.enabled();
	}

	/**
	 * Validates the whole device. Quarkus also applies method validation to constrained getters
	 * such as {@code @AssertTrue boolean isThresholdOrdered()}, so a failing getter throws instead
	 * of being reported. Such an exception is turned back into its violations.
	 */
	@SuppressWarnings("unchecked")
	private Set<ConstraintViolation<Object>> validate(final DeviceDescriptor device) {

		final var bean = deviceBean(device);

		try {
			return validator.validate(bean);
		} catch (final ValidationException e) {

			final var cause = ExceptionUtils.throwableOfType(e, ConstraintViolationException.class);

			if (cause == null) {
				throw e;
			}

			return (Set<ConstraintViolation<Object>>) (Set<?>) cause.getConstraintViolations();
		}
	}

	private static Object deviceBean(final DeviceDescriptor device) {

		final var instance = Arc
			.container()
			.instance(device.beanClass())
			.get();

		return ClientProxy.unwrap(instance);
	}

	private static boolean isOutOfRange(final EntityDescriptor descriptor, final Object value) {

		if (!isNumericEntity(descriptor)) {
			return false;
		}

		final var number = Values.toDouble(value);

		return !rangeOf(descriptor).contains(number);
	}

	private static Range<Double> rangeOf(final EntityDescriptor descriptor) {
		return Range.of(descriptor.min(), descriptor.max());
	}

	private static String messages(final Set<ConstraintViolation<Object>> violations) {
		return violations
			.stream()
			.map(ConstraintViolation::getMessage)
			.sorted()
			.collect(joining("; "));
	}

	/**
	 * Devices and their entities. Accessed only under the registry lock.
	 *
	 * @param devices device descriptors by bean class
	 * @param entities entities by device identifier, then by entity identifier
	 */
	private record Model(
		Map<Class<?>, DeviceDescriptor> devices,
		Map<String, Map<String, EntityState<?>>> entities) {

		Model() {
			this(new LinkedHashMap<>(), new LinkedHashMap<>());
		}

		void add(final EntityState<?> state) {

			final var device = state
				.descriptor()
				.device();

			devices.putIfAbsent(device.beanClass(), device);

			final var address = state.address();
			final var deviceEntities = entities
				.computeIfAbsent(address.device(), id -> new LinkedHashMap<>());

			if (deviceEntities.putIfAbsent(address.entity(), state) != null) {
				throw new IllegalStateException("Duplicate entity " + address);
			}
		}

		List<DeviceDescriptor> allDevices() {
			return List.copyOf(devices.values());
		}

		List<EntityState<?>> allEntities() {
			return entities
				.values()
				.stream()
				.flatMap(deviceEntities -> deviceEntities.values().stream())
				.toList();
		}

		List<EntityState<?>> entitiesOf(final String deviceId) {

			final var deviceEntities = entities.getOrDefault(deviceId, Map.of());

			return List.copyOf(deviceEntities.values());
		}

		Optional<EntityState<?>> find(final EntityAddress address) {

			if (address.device() == null) {
				return findUnique(address.entity());
			}

			final var deviceEntities = entities.getOrDefault(address.device(), Map.of());
			final var state = deviceEntities.get(address.entity());

			return Optional.ofNullable(state);
		}

		private Optional<EntityState<?>> findUnique(final String entityId) {

			final var found = entities
				.values()
				.stream()
				.<EntityState<?>> map(deviceEntities -> deviceEntities.get(entityId))
				.filter(Objects::nonNull)
				.toList();

			if (found.size() != 1) {
				return Optional.empty();
			}

			return Optional.of(found.getFirst());
		}
	}
}
