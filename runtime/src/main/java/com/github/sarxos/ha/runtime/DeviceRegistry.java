package com.github.sarxos.ha.runtime;

import static com.github.sarxos.ha.utils.EntityUtils.isNumericEntity;
import static com.github.sarxos.ha.utils.EntityUtils.isReducerEntity;
import static com.github.sarxos.ha.utils.EntityUtils.isWritableEntity;
import static java.util.stream.Collectors.joining;
import static java.util.stream.Collectors.toSet;
import static org.apache.commons.lang3.StringUtils.isBlank;
import static org.apache.commons.lang3.exception.ExceptionUtils.throwableOfType;

import java.time.Duration;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

import org.apache.commons.lang3.Range;
import org.apache.commons.lang3.concurrent.locks.LockingVisitors;
import org.apache.commons.lang3.concurrent.locks.LockingVisitors.ReentrantLockVisitor;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.api.Tick;
import com.github.sarxos.ha.api.TimeService;
import com.github.sarxos.ha.runtime.CommandGuard.Trial.Passed;
import com.github.sarxos.ha.runtime.CommandGuard.Trial.Refused;
import com.github.sarxos.ha.runtime.DeviceMessage.EndRestore;
import com.github.sarxos.ha.runtime.DeviceMessage.ReadSensors;
import com.github.sarxos.ha.runtime.DeviceMessage.RestoreValue;
import com.github.sarxos.ha.runtime.DeviceMessage.SetValue;
import com.github.sarxos.ha.runtime.DeviceMessage.StartDevice;
import com.github.sarxos.ha.runtime.HeldChanges.HeldChange;
import com.github.sarxos.ha.utils.EntityUtils;

import io.quarkus.arc.Arc;
import io.quarkus.arc.ClientProxy;
import io.quarkus.logging.Log;
import io.quarkus.runtime.LaunchMode;
import io.quarkus.runtime.StartupEvent;
import jakarta.annotation.Priority;
import jakarta.enterprise.event.Event;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.ValidationException;
import jakarta.validation.Validator;
import jakarta.validation.metadata.PropertyDescriptor;


/**
 * Registry of all devices and entities, and the single entry point for commands from every
 * transport. Commands are parsed, range checked and validated with Bean Validation against the
 * whole device before they take effect.
 */
@Singleton
public class DeviceRegistry {

	/**
	 * Startup priority at which all entities are registered. Everything that registers entities runs
	 * earlier. The transports announce the entities later, and the devices start at the very end,
	 * see {@link #onStarted(StartupEvent)}.
	 */
	public static final int REGISTERED_PRIORITY = 3000;

	/**
	 * Source of values restored from the broker after start.
	 */
	public static final String RESTORE = "restore";

	/**
	 * Selects the computed sensors of all devices.
	 */
	private static final Predicate<EntityState<?>> ALL_NODES = _ -> true;

	/**
	 * All devices, entities and behaviors, together with the registry lock. The model itself is
	 * available only inside a call of this visitor, while the lock is held.
	 */
	private final ReentrantLockVisitor<Model> lockedModel = LockingVisitors.reentrantLockVisitor(new Model());

	/**
	 * Dependencies of computed sensors. Accessed only under the registry lock.
	 */
	private final DependencyGraph graph = new DependencyGraph(this::isComputing);

	/**
	 * Changes of the devices that are not ready yet. Accessed only under the registry lock.
	 */
	private final HeldChanges heldChanges = new HeldChanges();

	/**
	 * How many transactions are open on the thread that holds the lock. Zero when no transaction is
	 * open. Accessed only under the registry lock.
	 */
	private int depth;

	/**
	 * The restore of all devices after a restart, with the only clock of the restore window.
	 */
	private final RestoreProtocol restore = new RestoreProtocol();

	/**
	 * The last check of each command before the commit. It lets every command pass until the
	 * reducers set their own guard at start.
	 */
	private volatile CommandGuard guard = CommandGuard.NONE;

	/**
	 * True when all startup observers have run. Before that a loop of computed sensors fails the
	 * start. After that it is only logged, so the transports and the scheduler continue to work.
	 */
	private volatile boolean started;

	@Inject
	Validator validator;

	@Inject
	IotDeviceConfig config;

	@Inject
	TimeService time;

	@Inject
	ReducerStateCodec reducerStates;

	@Inject
	Event<DeviceReadyEvent> deviceReady;

	@Inject
	Event<RestoreEndedEvent> restoreEnded;

	@Inject
	Event<CommandRejectedEvent> commandRejected;

	/**
	 * Runs the action as one transaction under the registry lock. Ticks, commands and value changes
	 * never interleave. All writes in the action are grouped - when the outermost transaction ends,
	 * each computed sensor that read a changed entity is computed again, but only once.
	 *
	 * @param action the action to run
	 */
	public void transaction(final Runnable action) {
		write(_ -> {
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
		return lockedModel.applyReadLocked(Model::allDevices);
	}

	/**
	 * Returns all registered entities.
	 *
	 * @return Entities of all devices, in registration order
	 */
	public List<EntityState<?>> entities() {
		return lockedModel.applyReadLocked(Model::allEntities);
	}

	/**
	 * Returns the entities of one device.
	 *
	 * @param deviceId device identifier
	 * @return Entities of the device, empty for an unknown device
	 */
	public List<EntityState<?>> entities(final String deviceId) {
		return lockedModel.applyReadLocked(model -> model.entitiesOf(deviceId));
	}

	/**
	 * Finds an entity.
	 *
	 * @param address entity address, its device may be {@code null} when the entity is unique
	 * @return The entity, or empty when not found or not unique
	 */
	public Optional<EntityState<?>> findEntity(final EntityAddress address) {
		return lockedModel.applyReadLocked(model -> model.find(address));
	}

	/**
	 * Applies a command from a transport. The behavior of the device decides what happens - a
	 * running device applies the command at once, a device that is not ready yet rejects it. A
	 * rejected command is logged, and the transports hear about it.
	 *
	 * @param address entity address, its device may be {@code null} when the entity is unique
	 * @param raw value in wire format, for example {@code ON} or {@code 42.5}
	 * @param source transport identifier, becomes {@link Changed#source()}
	 * @return Accepted, or rejected with a reason
	 */
	public CommandResult command(final EntityAddress address, final String raw, final String source) {
		return write(model -> deliver(model, new SetValue(address, raw, source)));
	}

	/**
	 * Starts the restore of values from before the restart. Each device with entities to restore
	 * waits for its values until all of them come, or until the restore window ends, and then it
	 * reads its sensors and gets ready. The other devices do not wait, they get ready at the end of
	 * the start. When the window ends, the registry fires {@link RestoreEndedEvent}.
	 *
	 * @param entities entities to restore, of any devices
	 * @param window how long the values can come, zero turns the restore off
	 */
	public void startRestore(final Collection<EntityState<?>> entities, final Duration window) {

		final var deadline = time.plus(window);

		// With a zero window no value can come in time, so no device waits. The window still
		// ends at the next tick, with RestoreEndedEvent.

		final var restored = window.isZero() ? List.<EntityState<?>> of() : entities;

		write(model -> {
			restore
				.initiate(restored, deadline)
				.forEach(model::become);
			restore
				.takeEarly()
				.forEach(value -> restoreValue(model, value.address(), value.raw()));
			return null;
		});
	}

	/**
	 * Ends the restore without a start. All devices get ready with their initial values, and values
	 * from before the restart are ignored. Use it when no tick can end the restore window.
	 * {@link RestoreEndedEvent} is not fired.
	 */
	public void skipRestore() {
		write(model -> {
			restore.skip();
			return null;
		});
	}

	/**
	 * Checks whether ticks come. Without them nothing reads a sensor again, and the restore window
	 * never ends. In tests ticks are disabled in the config, but the test kit fires them itself.
	 *
	 * @return True when ticks come
	 */
	public boolean isTicking() {

		final var isTickEnabled = config
			.tick()
			.enabled();

		return isTickEnabled || LaunchMode.current() == LaunchMode.TEST;
	}

	/**
	 * Checks whether the device of an entity is ready, so its code and its commands work. Until then
	 * the device waits for its values from before the restart, or for the first values of its
	 * sensors.
	 *
	 * @param state an entity of the device
	 * @return True when the device is ready
	 */
	boolean isRunning(final EntityState<?> state) {
		return isReady(deviceIdOf(state));
	}

	/**
	 * Checks whether a device is ready, see {@link #isRunning}. A device never stops being ready.
	 *
	 * @param deviceId identifier of a registered device
	 * @return True when the device is ready
	 */
	public boolean isReady(final String deviceId) {
		return lockedModel.applyReadLocked(model -> model.behaviorOf(deviceId) instanceof Running);
	}

	/**
	 * Checks whether the graph can compute a node now, see
	 * {@link DeviceBehavior#isComputing(EntityState)}.
	 *
	 * @param node the state of the node
	 * @return True when the node can be computed
	 */
	private boolean isComputing(final EntityState<?> node) {

		final var deviceId = deviceIdOf(node);

		return lockedModel.applyReadLocked(model -> model
			.behaviorOf(deviceId)
			.isComputing(node));
	}

	/**
	 * Restores the value of an entity from before the restart, for example a value retained by the
	 * MQTT broker. The value takes effect together with the other values of the device, when the
	 * last one comes or when the restore window ends. A value that comes before
	 * {@link #startRestore} is kept until the start, also when its entity does not exist yet. A
	 * value that comes too late, or for an unknown entity or an entity that is not restored, is
	 * ignored.
	 *
	 * @param address entity address
	 * @param raw value in wire format
	 */
	public void restoreValue(final EntityAddress address, final String raw) {

		// After the restore, values still come - the broker sends back each state that the
		// application publishes. They are ignored here, without the lock.

		if (restore.isEnded()) {
			return;
		}

		write(model -> {
			if (restore.isStarted()) {
				restoreValue(model, address, raw);
			} else {
				restore.keep(address, raw);
			}
			return null;
		});
	}

	/**
	 * Gives a value from before the restart to the device of its entity.
	 */
	private void restoreValue(final Model model, final EntityAddress address, final String raw) {
		model
			.find(address)
			.ifPresent(state -> deliver(model, deviceIdOf(state), new RestoreValue(state, raw)));
	}

	/**
	 * Checks whether the state of an entity must not be published yet, because its device is not
	 * ready. The entity can still get its value from before the restart, and until then the broker
	 * must keep that value.
	 *
	 * @param state the entity
	 * @return True when the state must not be published yet
	 */
	public boolean isHolding(final EntityState<?> state) {
		return !isRunning(state);
	}

	/**
	 * Holds a change of an entity when its device is not ready yet. Its observers must not run
	 * before all entities have their values. The registry fires the change when the device is ready.
	 * A device that has just got ready fires its held changes one by one. A new change of an entity
	 * that still waits joins the held one, so the observers get one event with the right old value.
	 *
	 * @param state the entity that changed
	 * @param oldValue the effective value before the change
	 * @param source who changed the value
	 * @return True when the registry holds the change, false when the entity must fire it now
	 */
	boolean hold(final EntityState<?> state, final Object oldValue, final String source) {
		return write(_ -> {

			if (isRunning(state) && !heldChanges.isHeld(state)) {
				return false;
			}

			heldChanges.hold(state, oldValue, source);

			return true;
		});
	}

	/**
	 * Lets the devices that are not ready yet read their sensors again, and ends the restore when
	 * the restore window is over. Devices that still wait for their values then get
	 * {@link EndRestore}. Ticks come under the registry lock, see {@link Ticker}.
	 *
	 * @param tick the tick
	 */
	void onTick(@Observes @Priority(TickPriority.DEVICES) final Tick tick) {

		// The end of the restore comes second. A device that starts because of it reads its sensors
		// at once, so it does not need the tick.

		write(model -> {
			model
				.deviceIds(Initializing.class)
				.forEach(deviceId -> deliver(model, deviceId, new ReadSensors(tick)));
			return null;
		});

		final var at = tick.at();

		if (!restore.isOver(at)) {
			return;
		}

		final var end = restore.end(at);

		write(model -> {
			model
				.deviceIds(Restoring.class)
				.forEach(deviceId -> deliver(model, deviceId, end));
			return null;
		});

		restoreEnded.fire(new RestoreEndedEvent(at));
	}

	/**
	 * Registers a new entity, and its device when it is the first entity of the device.
	 *
	 * @param state the entity
	 * @throws IllegalStateException when the device already has an entity with the same identifier
	 */
	void register(final EntityState<?> state) {

		write(model -> {
			model.add(state);
			return null;
		});

		Log.debugf("Registered entity %s (%s)", state.address(), state.descriptor().kind());
	}

	/**
	 * Adds a node to the dependency graph: a computed sensor, the state of a reducer or an entity
	 * with {@code @When}. The node is computed for the first time at the end of the outermost
	 * transaction, and again after each change of an entity it reads. Each computation is timed,
	 * because it runs under the registry lock.
	 *
	 * @param node the registered state of the node
	 * @param evaluation computes the node
	 */
	void compute(final EntityState<?> node, final DependencyGraph.Evaluation evaluation) {

		final var timed = timed(node, evaluation);

		write(_ -> {
			graph.add(node, timed);
			return null;
		});
	}

	/**
	 * Wraps a computation of a node, so a slow computation gives a warning.
	 *
	 * @param node the state of the node
	 * @param evaluation computes the node
	 * @return The same computation, timed
	 */
	private DependencyGraph.Evaluation timed(final EntityState<?> node, final DependencyGraph.Evaluation evaluation) {
		return () -> {

			final var start = time.nanoTime();
			final var tracked = evaluation.evaluate();
			final var elapsed = Duration.ofNanos(time.nanoTime() - start);

			warnWhenSlow(node, elapsed);

			return tracked;
		};
	}

	/**
	 * Warns when the method of a node took longer than
	 * {@code quarkus.iot-device.computed.slow-threshold}. The method runs under the registry lock,
	 * so all other changes and reads of the registry wait for it. The warning comes for each slow
	 * call, because a slow call is a real problem each time it happens.
	 *
	 * @param node the state of the node
	 * @param elapsed how long the method took
	 */
	private void warnWhenSlow(final EntityState<?> node, final Duration elapsed) {

		final var threshold = config
			.computed()
			.slowThreshold();

		final var isSlow = elapsed.compareTo(threshold) > 0;

		if (!isSlow) {
			return;
		}

		final var what = node
			.descriptor()
			.isReducer() ? "Reducer" : "Computed sensor";

		final var message = """
			%s %s took %s ms, more than %s ms. The method runs under the registry lock, and all \
			other changes wait for it. Make the method fast and without IO (files, network, \
			hardware). Read IO in a sensor method with @Sampling."""
			.formatted(what, node.address(), elapsed.toMillis(), threshold.toMillis());

		Log.warn(message);
	}

	/**
	 * Marks a node of the graph dirty without a change of its inputs, for example a reducer that
	 * takes the time. The node is computed at the end of the outermost transaction.
	 *
	 * @param node the state of a computed sensor or of a reducer
	 */
	void touch(final EntityState<?> node) {
		write(_ -> {
			graph.touch(node);
			return null;
		});
	}

	/**
	 * Computes at once the nodes of the graph that read only this node, and leaves the other dirty
	 * nodes to the end of the outermost transaction. The reducers call it when a command sets their
	 * state, so the entities with {@code @When} show the new state before the command fires its
	 * changes.
	 *
	 * @param node the node that changed, for example the state of a reducer
	 */
	void computeSoleReaders(final EntityState<?> node) {
		write(_ -> {
			graph.recomputeSoleReaders(node);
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
		return lockedModel.applyWriteLocked(model -> {

			final var outermost = depth == 0;

			depth++;

			try {

				final var result = action.apply(model);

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
	 * Computes the dirty sensors of all devices, see {@link #settle(Predicate)}.
	 */
	private void settle() {
		settle(ALL_NODES);
	}

	/**
	 * Computes some dirty sensors until none of them is dirty. When the sensors are still dirty after
	 * {@code quarkus.iot-device.computed.max-rounds} rounds, there is a loop, and the computation
	 * stops. The changes of the transaction stay.
	 *
	 * @param filter selects the sensors to compute, the other ones stay dirty
	 */
	private void settle(final Predicate<EntityState<?>> filter) {

		final var limit = config
			.computed()
			.maxRounds();

		for (var round = 0; !graph.isSettled(filter); round++) {

			if (round == limit) {
				stopLoop(limit, filter);
				return;
			}

			graph.recompute(filter);
		}
	}

	/**
	 * Stops a loop of computed sensors. The dirty sensors keep the values of the last round. Before
	 * the end of the start, the loop is an error in the device model, so it fails the start. After
	 * the start, the loop is only logged. An exception would go to the code that changed an entity,
	 * for example a transport or the scheduler, and could stop it.
	 *
	 * @param limit the max number of rounds
	 * @param filter selects the sensors that were computed
	 * @throws ComputationLoopException when the application did not start yet
	 */
	private void stopLoop(final int limit, final Predicate<EntityState<?>> filter) {

		final var sensors = graph
			.takeDirty(filter)
			.stream()
			.map(EntityState::address)
			.map(EntityAddress::toString)
			.collect(joining(", "));

		final var message = """
			Computed sensors %s still change after %s rounds of computation. \
			An observer of a computed sensor probably changes an entity that the sensor reads. \
			Remove this loop, or set a larger quarkus.iot-device.computed.max-rounds when the chain \
			is long but has an end.""".formatted(sensors, limit);

		if (!started) {
			throw new ComputationLoopException(message);
		}

		Log.error(message);
	}

	/**
	 * Starts the devices that do not wait for values from before the restart, and marks the end of
	 * the start. Priority {@code Integer.MAX_VALUE} makes this observer the last at startup, so the
	 * beans that give the values, for example a serial port, are ready before the first read.
	 *
	 * @param event the startup event
	 */
	void onStarted(@Observes @Priority(Integer.MAX_VALUE) final StartupEvent event) {

		write(model -> {
			model
				.deviceIds(Restoring.class)
				.forEach(deviceId -> deliver(model, deviceId, new StartDevice()));
			return null;
		});

		started = true;
	}

	/**
	 * Gives an order to the behavior of the device of its entity. The address may have no device,
	 * when the entity is unique, so the device is taken from the entity.
	 */
	private CommandResult deliver(final Model model, final SetValue order) {

		final var found = model.find(order.address());

		final var result = found
			.map(DeviceRegistry::deviceIdOf)
			.map(deviceId -> deliver(model, deviceId, order))
			.orElseGet(() -> CommandResult.rejected("Unknown entity " + order.address()));

		if (result instanceof CommandResult.Rejected rejected) {
			reject(model, order, rejected.reason());
		}

		return result;
	}

	/**
	 * Gives a message to the behavior of a device, and keeps the behavior that it returns. The new
	 * behavior is kept before anything else happens, so observers see a running device, and their
	 * commands take effect at once.
	 */
	private CommandResult deliver(
		final Model model,
		final String deviceId,
		final DeviceMessage message) {

		final var current = model.behaviorOf(deviceId);
		final var context = new Context(model, deviceId);
		final var transition = current.receive(message, context);
		final var next = transition.next();

		if (next == current) {
			return transition.result();
		}

		model.become(deviceId, next);

		switch (next) {
			case Initializing _ -> deliver(model, deviceId, new StartDevice());
			case Running _ -> run(model, deviceId);
			case Restoring _ -> Log.debugf("Device %s waits for its values", deviceId);
		}

		return transition.result();
	}

	/**
	 * Lets the code of a device run, now that all its entities have their values. First the
	 * observers get the changes that waited, then the reducer runs its first step, and then the
	 * transports publish the states, so they publish what the logic decided from these values.
	 *
	 * @param model the model
	 * @param deviceId device identifier
	 */
	private void run(final Model model, final String deviceId) {

		heldChanges.release(deviceId, this::fireHeld);

		settleFirst(deviceId);

		final var entities = model.entitiesOf(deviceId);
		final var entityIds = entities
			.stream()
			.map(EntityState::id)
			.toList();

		Log.infof("Device %s ready with entities %s", deviceId, entityIds);

		ready(deviceId, entities);
	}

	/**
	 * Fires a change that waited until its device got ready. A failure of an observer is logged,
	 * and does not stop the start of the device. This is also true for an error, for example when a
	 * class is missing. Otherwise the other changes would wait without end.
	 */
	private void fireHeld(final EntityState<?> state, final HeldChange change) {
		try {
			state.fireHeld(change.oldValue(), change.source());
		} catch (final RuntimeException | StackOverflowError | LinkageError e) {
			Log.errorf(e, "Observers could not handle the first value of %s", state.address());
		}
	}

	/**
	 * Runs the first step of the reducer of a device that has just got ready, and computes the
	 * sensors that depend on what the observers changed. A failure of an observer is logged, and
	 * does not go to the caller, so it cannot stop the start of the application. The computation
	 * then continues with the other sensors. Only a loop of computed sensors at the start of the
	 * application fails the start, see {@link #stopLoop}.
	 *
	 * @param deviceId device identifier
	 */
	private void settleFirst(final String deviceId) {

		final var limit = config
			.computed()
			.maxRounds();

		var failures = 0;

		while (!graph.isSettled(ALL_NODES)) {

			// An observer can change an entity and then fail, each time again. This is a loop too. A
			// failure after which fewer sensors wait is not a part of a loop.

			if (failures == limit) {
				stopLoop(limit, ALL_NODES);
				return;
			}

			final var waiting = graph.countDirty();

			try {
				settle();
			} catch (final ComputationLoopException e) {
				throw e;
			} catch (final RuntimeException | StackOverflowError | LinkageError e) {
				Log.errorf(e, "Observers could not handle the first values of device %s", deviceId);
			}

			final var isProgress = graph.countDirty() < waiting;

			if (!isProgress) {
				failures++;
			}
		}
	}

	/**
	 * Notifies the transports that the device is ready, so they publish the states of all its
	 * entities. A failure of an observer is logged, and does not go to the caller.
	 */
	private void ready(final String deviceId, final List<EntityState<?>> entities) {
		try {
			deviceReady.fire(new DeviceReadyEvent(deviceId, entities));
		} catch (final RuntimeException | StackOverflowError | LinkageError e) {
			Log.errorf(e, "Observers could not handle that device %s got ready", deviceId);
		}
	}

	private static String deviceIdOf(final EntityState<?> state) {
		return state
			.address()
			.device();
	}

	/**
	 * Logs a rejected command, and tells the transports, so they show it to the user. A failure of
	 * an observer is logged, and does not go to the caller.
	 */
	private void reject(final Model model, final SetValue order, final String reason) {

		final var address = order.address();
		final var raw = order.raw();
		final var source = order.source();

		Log.warnf("Command %s=%s from %s rejected: %s", address, raw, source, reason);

		model
			.resolve(address)
			.map(resolved -> new CommandRejectedEvent(resolved, raw, source, reason))
			.ifPresent(this::fireRejected);
	}

	private void fireRejected(final CommandRejectedEvent rejected) {
		try {
			commandRejected.fire(rejected);
		} catch (final RuntimeException e) {
			Log.errorf(e, "Observers could not handle the rejected command for %s",
				rejected.address());
		}
	}

	/**
	 * Computed sensors that never stop changing, an error in the device model. It has its own type,
	 * because it fails the start of the application, and a failure of an observer does not.
	 */
	private static final class ComputationLoopException extends IllegalStateException {

		private static final long serialVersionUID = 1L;

		ComputationLoopException(final String message) {
			super(message);
		}
	}

	/**
	 * Registry operations for the behavior of one device. Made for one delivery of a message, under
	 * the registry lock, with the model the lock guards.
	 */
	private final class Context implements DeviceContext {

		/**
		 * The model, guarded by the registry lock that the delivery holds.
		 */
		private final Model model;

		private final String deviceId;

		Context(final Model model, final String deviceId) {
			this.model = model;
			this.deviceId = deviceId;
		}

		@Override
		public CommandResult execute(final SetValue order) {

			final var result = dispatch(model, order);

			settle();

			return result;
		}

		@Override
		public List<EntityState<?>> sensors() {
			return model
				.entitiesOf(deviceId)
				.stream()
				.filter(EntityUtils::isSamplingEntity)
				.toList();
		}

		@Override
		public Optional<String> assign(final Map<EntityState<?>, String> values) {
			return assignRestored(values);
		}

		@Override
		public void revert(final Map<EntityState<?>, Object> values) {
			values.forEach((state, value) -> state.updateRaw(value, RESTORE));
		}

		@Override
		public boolean isTicking() {
			return DeviceRegistry.this.isTicking();
		}

		@Override
		public void compute() {
			settle(node -> deviceId.equals(deviceIdOf(node)));
		}

		@Override
		public Optional<String> findBrokenRules() {

			final var device = model.device(deviceId);
			final var violations = validate(device);

			if (violations.isEmpty()) {
				return Optional.empty();
			}

			return Optional.of(messages(validateEachRule(device)));
		}
	}

	private CommandResult dispatch(final Model model, final SetValue order) {

		final var address = order.address();
		final var raw = order.raw();
		final var source = order.source();
		final var found = model.find(address);

		if (found.isEmpty()) {
			return CommandResult.rejected("Unknown entity " + address);
		}

		final var state = found.get();

		// The state has data that a text command cannot give, for example the time of a failure. So
		// it has no override either, and the inputs of the reducer have one instead.

		if (isReducerEntity(state)) {
			return CommandResult.rejected("""
				Entity %s is the state of the device logic, so only the logic changes it"""
				.formatted(state.id()));
		}

		if (isWritableEntity(state)) {
			return apply(state, raw, source);
		}
		if (overridesEnabled()) {
			return override(state, raw, source);
		}

		return CommandResult.rejected("Entity " + state.id() + " is read-only");
	}

	/**
	 * Assigns values from before the restart, all of them or none. The device is not ready yet, so
	 * the changes wait, see {@link #hold}. The state of a reducer does not go through the trial of a
	 * command. It is what the logic decided before the restart, so the logic does not have to accept
	 * it again.
	 *
	 * @param values the values, in wire format, by entity
	 * @return The reason why no value is assigned, empty when all of them are
	 */
	private Optional<String> assignRestored(final Map<EntityState<?>, String> values) {

		final var parsed = new LinkedHashMap<EntityState<?>, Object>();

		for (final var entry : values.entrySet()) {

			final var state = entry.getKey();
			final var raw = entry.getValue();

			if (!isWritableEntity(state) && !isReducerEntity(state)) {
				return Optional.of("Entity %s is read-only".formatted(state.id()));
			}

			try {
				parseRestored(state, raw).ifPresent(value -> parsed.put(state, value));
			} catch (final IllegalArgumentException e) {
				return Optional.of("%s - %s".formatted(state.id(), e.getMessage()));
			}
		}

		parsed.forEach((state, value) -> state.updateRaw(value, RESTORE));

		return Optional.empty();
	}

	/**
	 * Parses a value from before the restart.
	 *
	 * @param state the entity
	 * @param raw value in wire format
	 * @return The value, empty for a state of a reducer that starts again from the initial one
	 * @throws IllegalArgumentException when the value has a wrong format or is outside the range
	 */
	private Optional<Object> parseRestored(final EntityState<?> state, final String raw) {

		final var descriptor = state.descriptor();

		if (!isReducerEntity(state)) {
			return Optional.of(parse(descriptor, raw));
		}

		final var restored = reducerStates.read(descriptor.reduction(), raw);

		if (restored.isEmpty()) {
			Log.infof("Reducer %s starts from its initial state, because %s has @Transient",
				state.address(), raw);
		}

		return restored;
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
	 * Assigns the values, validates each device once, and either commits all values or reverts all
	 * of them. The old values are kept in a {@link LinkedHashMap}, because an entity may have no
	 * value yet, and the commits go in the order of the given values. After Bean Validation the
	 * guard checks the command too, for example a trial on the reducer of the device.
	 */
	private CommandResult assignValidated(
		final Map<EntityState<?>, Object> values,
		final String source) {

		final var oldValues = new LinkedHashMap<EntityState<?>, Object>();

		values.forEach((state, value) -> {
			oldValues.put(state, state.get());
			state.assignRaw(value);
		});

		final var violations = revertOnFailure(oldValues, () -> validateDevicesOf(values.keySet()));

		if (!violations.isEmpty()) {
			return revert(oldValues, messages(violations));
		}

		final var trial = revertOnFailure(oldValues, () -> guard.check(values, source));

		return switch (trial) {
			case Refused refused -> revert(oldValues, refused.reason());
			case Passed passed -> commit(oldValues, source, passed);
		};
	}

	/**
	 * Runs a check of a command while the new values are assigned without a commit. When the check
	 * itself fails, the old values go back before the error goes up. The new values must not stay
	 * in the entities without a commit and without a Changed event.
	 *
	 * @param <T> the type of the result of the check
	 * @param oldValues the entities and their values before the command
	 * @param check the check, for example Bean Validation of the devices
	 * @return The result of the check
	 */
	private static <T> T revertOnFailure(final Map<EntityState<?>, Object> oldValues, final Supplier<T> check) {
		try {
			return check.get();
		} catch (final RuntimeException e) {
			oldValues.forEach(EntityState::assignRaw);
			throw e;
		}
	}

	/**
	 * Gives the old values back to the entities after a refused command. The new values never had
	 * an event, so nobody saw them.
	 *
	 * @param oldValues the entities and their values before the command
	 * @param reason why the command is refused
	 * @return The rejected result with the reason
	 */
	private static CommandResult revert(final Map<EntityState<?>, Object> oldValues, final String reason) {

		oldValues.forEach(EntityState::assignRaw);

		return CommandResult.rejected(reason);
	}

	/**
	 * Runs the action of the guard, and then commits the new values in the order of the command.
	 * The order keeps the observers free of glitches: the action sets the reducer state and
	 * computes its entities with {@code @When}, so when the command fires its changes, they already
	 * show the result of the command. For example, an observer of a pump switch that a command
	 * turns ON already sees the state {@code Running} and the failure sensor OFF. The other
	 * dependent sensors are computed at the end of the outermost transaction, as usual.
	 * <p>
	 * The values are committed also when the action fails, for example when an observer of the
	 * reducer state throws. The action changes the state before its observers run, so the values of
	 * the command must follow it, and the transports must hear about them. The failure then goes to
	 * the caller.
	 *
	 * @param oldValues the entities and their values before the command
	 * @param source the source of the command
	 * @param passed the result of the guard, with its action before the commit
	 * @return The accepted result
	 */
	private static CommandResult commit(
		final Map<EntityState<?>, Object> oldValues,
		final String source,
		final Passed passed) {

		try {
			passed
				.beforeCommit()
				.run();
		} finally {
			oldValues.forEach((state, oldValue) -> state.commit(oldValue, source));
		}

		return CommandResult.accepted();
	}

	/**
	 * Sets the guard of all commands. The reducers set it at start, see {@link ReducerEvaluator}.
	 *
	 * @param guard the last check of each command before the commit
	 */
	void guardCommands(final CommandGuard guard) {
		this.guard = guard;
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

		final var value = parseValue(descriptor, raw);

		if (isOutOfRange(descriptor, value)) {

			final var id = descriptor.id();
			final var range = rangeOf(descriptor);
			final var message = "Value %s of %s is outside range %s".formatted(raw, id, range);

			throw new IllegalArgumentException(message);
		}

		return value;
	}

	/**
	 * Parses a value in wire format. Home Assistant converts the unit of a number that has a device
	 * class, for example when it displays a limit in degrees Fahrenheit and the device has it in
	 * degrees Celsius. It does not round the result, so 67 comes as 19.44. A whole number with a
	 * device class is therefore rounded. Without a device class nothing converts the value, so a
	 * fraction is a mistake of the sender and it is refused.
	 *
	 * @param descriptor the entity
	 * @param raw the value in wire format
	 * @return Parsed value
	 * @throws IllegalArgumentException when the value has a wrong format
	 */
	private static Object parseValue(final EntityDescriptor descriptor, final String raw) {

		final var valueType = descriptor.valueType();
		final var hasDeviceClass = descriptor.deviceClass() != null;

		if (isNumericEntity(descriptor) && hasDeviceClass) {
			return Values.parseRounded(raw, valueType);
		}

		return Values.parse(raw, valueType);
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
	 * of being reported. Such an exception is turned back into its violations, see {@link #violations}.
	 */
	private Set<ConstraintViolation<Object>> validate(final DeviceDescriptor device) {

		final var bean = deviceBean(device);

		return violations(() -> validator.validate(bean));
	}

	/**
	 * Validates each rule of a device separately, and returns the violations of all of them. The
	 * usual validation is not enough to compare the broken rules of two moments. A rule is a method
	 * that Quarkus validates also when somebody calls it, so the first broken one throws, and the
	 * validator does not get to the next ones.
	 *
	 * @param device the device
	 * @return Violations of all broken rules
	 */
	private Set<ConstraintViolation<Object>> validateEachRule(final DeviceDescriptor device) {

		final var bean = deviceBean(device);

		// The validation of the whole device also finds the constraints that no property has.

		final var all = new LinkedHashSet<>(validate(device));

		validator
			.getConstraintsForClass(bean.getClass())
			.getConstrainedProperties()
			.stream()
			.map(PropertyDescriptor::getPropertyName)
			.map(rule -> violations(() -> validator.validateProperty(bean, rule)))
			.forEach(all::addAll);

		return all;
	}

	/**
	 * Runs a validation, and takes the violations also from the exception of a broken rule.
	 *
	 * @param validation the validation
	 * @return The violations, empty when there are none
	 */
	@SuppressWarnings("unchecked")
	private static Set<ConstraintViolation<Object>> violations(
		final Supplier<Set<ConstraintViolation<Object>>> validation) {

		try {
			return validation.get();
		} catch (final ValidationException e) {

			final var cause = throwableOfType(e, ConstraintViolationException.class);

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
			.distinct()
			.sorted()
			.collect(joining("; "));
	}

	/**
	 * Devices, their entities and their behaviors. Accessed only under the registry lock.
	 *
	 * @param devices device descriptors by bean class
	 * @param entities entities by device identifier, then by entity identifier
	 * @param behaviors behaviors by device identifier, each device starts with {@link Restoring}
	 */
	private record Model(
		Map<Class<?>, DeviceDescriptor> devices,
		Map<String, Map<String, EntityState<?>>> entities,
		Map<String, DeviceBehavior> behaviors) {

		Model() {
			this(new LinkedHashMap<>(), new LinkedHashMap<>(), new LinkedHashMap<>());
		}

		DeviceBehavior behaviorOf(final String deviceId) {
			return behaviors.getOrDefault(deviceId, Running.INSTANCE);
		}

		void become(final String deviceId, final DeviceBehavior behavior) {
			behaviors.put(deviceId, behavior);
		}

		/**
		 * Finds the devices that have a behavior now.
		 *
		 * @param behavior the class of the behavior
		 * @return Device identifiers, in registration order
		 */
		List<String> deviceIds(final Class<? extends DeviceBehavior> behavior) {
			return behaviors
				.entrySet()
				.stream()
				.filter(entry -> behavior.isInstance(entry.getValue()))
				.map(Map.Entry::getKey)
				.toList();
		}

		DeviceDescriptor device(final String deviceId) {
			return devices
				.values()
				.stream()
				.filter(device -> deviceId.equals(device.id()))
				.findFirst()
				.orElseThrow();
		}

		void add(final EntityState<?> state) {

			final var device = state
				.descriptor()
				.device();

			devices.putIfAbsent(device.beanClass(), device);
			behaviors.computeIfAbsent(device.id(), deviceId -> new Restoring(deviceId, List.of()));

			final var address = state.address();
			final var deviceEntities = entities
				.computeIfAbsent(address.device(), _ -> new LinkedHashMap<>());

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

		/**
		 * Completes the address with the device of its entity. An address that names a device is
		 * kept when the device exists, also when the entity does not.
		 *
		 * @param address entity address, its device may be {@code null} when the entity is unique
		 * @return The address with its device, or empty when the device is not known
		 */
		Optional<EntityAddress> resolve(final EntityAddress address) {

			if (address.device() == null) {
				return findUnique(address.entity())
					.map(EntityState::address);
			}

			return Optional
				.of(address)
				.filter(known -> entities.containsKey(known.device()));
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
