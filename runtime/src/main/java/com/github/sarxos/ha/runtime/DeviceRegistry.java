package com.github.sarxos.ha.runtime;

import static com.github.sarxos.ha.utils.EntityUtils.isNumericEntity;
import static com.github.sarxos.ha.utils.EntityUtils.isWritableEntity;
import static java.util.stream.Collectors.joining;
import static org.apache.commons.lang3.StringUtils.isBlank;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

import org.apache.commons.lang3.Range;
import org.apache.commons.lang3.concurrent.locks.LockingVisitors;
import org.apache.commons.lang3.concurrent.locks.LockingVisitors.ReentrantLockVisitor;
import org.apache.commons.lang3.exception.ExceptionUtils;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.utils.EntityUtils;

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
	 * True when all startup observers have run. Before that a loop of computed sensors fails the
	 * start. After that it is only logged, so the transports and the scheduler continue to work.
	 */
	private volatile boolean started;

	@Inject
	Validator validator;

	@Inject
	HaConfig config;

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
	 * Applies a command from a transport.
	 *
	 * @param address entity address, its device may be {@code null} when the entity is unique
	 * @param raw value in wire format, for example {@code ON} or {@code 42.5}
	 * @param source transport identifier, becomes {@link Changed#source()}
	 * @return Accepted or rejected with a reason
	 */
	public CommandResult command(final EntityAddress address, final String raw, final String source) {

		final var result = write(m -> dispatch(address, raw, source));

		if (result instanceof CommandResult.Rejected rejected) {
			Log.warnf("Command %s=%s from %s rejected: %s", address, raw, source, rejected.reason());
		}

		return result;
	}

	/**
	 * Restores a writable entity value retained by the broker. Invalid values are rejected.
	 *
	 * @param address entity address
	 * @param raw value in wire format
	 * @return Accepted or rejected with a reason
	 */
	public CommandResult restore(final EntityAddress address, final String raw) {
		return write(m -> restoreValue(address, raw));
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

	private CommandResult restoreValue(final EntityAddress address, final String raw) {
		return find(address)
			.filter(EntityUtils::isWritableEntity)
			.map(state -> apply(state, raw, RESTORE))
			.orElseGet(() -> CommandResult.rejected("Nothing to restore for " + address));
	}

	private CommandResult apply(final EntityState<?> state, final String raw, final String source) {

		final var descriptor = state.descriptor();
		final Object value;

		try {
			value = Values.parse(raw, descriptor.valueType());
		} catch (final IllegalArgumentException e) {
			return CommandResult.rejected(e.getMessage());
		}

		if (isOutOfRange(descriptor, value)) {
			return CommandResult.rejected("Value " + raw + " of " + descriptor.id() + " is outside range "
				+ rangeOf(descriptor));
		}

		return assignValidated(state, value, source);
	}

	/**
	 * Assigns the value, validates the whole device and either commits the value or reverts it.
	 */
	private CommandResult assignValidated(final EntityState<?> state, final Object value, final String source) {

		final var oldValue = state.get();

		state.assignRaw(value);

		final var device = state
			.descriptor()
			.device();
		final var violations = validate(device);

		if (!violations.isEmpty()) {
			state.assignRaw(oldValue);
			return CommandResult.rejected(messages(violations));
		}

		state.commit(oldValue, source);

		return CommandResult.accepted();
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
