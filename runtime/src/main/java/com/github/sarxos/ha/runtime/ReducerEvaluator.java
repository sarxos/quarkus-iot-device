package com.github.sarxos.ha.runtime;

import static com.github.sarxos.ha.utils.EntityUtils.isWritableEntity;
import static java.util.function.Function.identity;
import static java.util.stream.Collectors.joining;
import static java.util.stream.Collectors.toMap;

import java.time.Instant;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.api.Tick;
import com.github.sarxos.ha.api.TimeService;
import com.github.sarxos.ha.runtime.CommandGuard.Trial;
import com.github.sarxos.ha.runtime.CommandGuard.Trial.Passed;
import com.github.sarxos.ha.runtime.CommandGuard.Trial.Refused;
import com.github.sarxos.ha.runtime.DeviceMethods.DeviceMethod;
import com.github.sarxos.ha.runtime.ReadTracker.Tracked;
import com.github.sarxos.ha.runtime.ReadTracker.Tracked.Failure;
import com.github.sarxos.ha.runtime.ReadTracker.Tracked.Success;
import com.github.sarxos.ha.runtime.ReducerArgument.Current;
import com.github.sarxos.ha.runtime.ReducerArgument.Input;
import com.github.sarxos.ha.runtime.ReducerArgument.Now;

import io.quarkus.logging.Log;
import io.quarkus.runtime.StartupEvent;
import jakarta.annotation.Priority;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.invoke.Invoker;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Runs the reducers of devices - methods with {@code @Reducer}. A reducer is not a new engine. It
 * is one more node in the dependency graph of the registry, next to the computed sensors:
 * <ul>
 * <li>The state of the reducer is a registered entity of kind {@link EntityKind#REDUCER}. Its node
 * calls the reducer method and depends on the entities the method takes as parameters.</li>
 * <li>Each {@code @When} entity is a node that depends only on the state, and is ON while the
 * state is an instance of its class.</li>
 * </ul>
 * Thus the registry gives the reducer all it gives the computed sensors: one step after many
 * changes in one transaction, the order without glitches (the {@code @When} entities always see
 * the new state), and the limit of rounds against loops.
 * <p>
 * Time is not an entity, so its change marks nothing in the graph. A reducer that takes the time
 * is touched on each tick instead, and runs once at the end of the tick transaction. Thus the
 * time does not flood the bus with a change every second.
 * <p>
 * After a restart the state comes back from the broker, like the value of a switch. Until then the
 * steps change nothing, see {@link DeviceRegistry#isRestoring}. The registry runs the first real
 * step when the device has its values from before the restart.
 * <p>
 * The dependencies of a reducer are static. They come from the signature, which the extension
 * checked at build time, and not from what the method reads. A read of another entity in the body
 * of the method is a bug, and this bean warns about it once for each entity.
 */
@Singleton
public class ReducerEvaluator {

	/**
	 * Startup priority of the registration. The reducers start after the computed sensors, because
	 * a reducer can take a computed sensor as an input, and before the registry validates the
	 * devices.
	 */
	static final int REGISTRATION_PRIORITY = SensorSampler.REGISTRATION_PRIORITY + 10;

	/**
	 * The reducer of one device with all it needs for a step.
	 *
	 * @param descriptor the descriptor of the state, with the reduction from the build
	 * @param state the entity with the current state
	 * @param inputs the entities the reducer takes, by entity identifier
	 * @param invoker calls the reducer method
	 */
	private record RegisteredReducer(
		EntityDescriptor descriptor,
		EntityState<Object> state,
		Map<String, EntityState<?>> inputs,
		Invoker<Object, Object> invoker) {

		/**
		 * Returns the dependencies of the reducer in the graph.
		 *
		 * @return The entities the reducer takes
		 */
		Set<EntityState<?>> reads() {
			return Set.copyOf(inputs.values());
		}

		/**
		 * Returns the parameters of the reducer method.
		 *
		 * @return The arguments, in the order of the parameters
		 */
		List<ReducerArgument> arguments() {
			return descriptor
				.reduction()
				.arguments();
		}

		/**
		 * Returns the class of the initial state, which a command "off" asks for.
		 *
		 * @return The class from {@code @Reducer(initial)}
		 */
		Class<?> initial() {
			return descriptor
				.reduction()
				.initial();
		}

		/**
		 * Checks whether the reducer takes the time, so it runs on each tick.
		 *
		 * @return True when the method has an {@link Instant} parameter
		 */
		boolean isTimed() {
			return descriptor
				.reduction()
				.isTimed();
		}

		/**
		 * Checks whether the reducer must wait. A primitive parameter cannot take {@code null}, so
		 * the reducer waits until each of its required inputs has a value.
		 *
		 * @return True when a required input has no value yet
		 */
		boolean isWaiting() {
			return arguments()
				.stream()
				.filter(Input.class::isInstance)
				.map(Input.class::cast)
				.filter(Input::required)
				.map(input -> inputs.get(input.entity()))
				.anyMatch(input -> input.peek() == null);
		}
	}

	/**
	 * A {@code @When} entity that takes commands, with the reducer whose state it shows.
	 *
	 * @param reducer the registered reducer
	 * @param projection the descriptor of the {@code @When} entity
	 */
	private record CommandTarget(RegisteredReducer reducer, EntityDescriptor projection) {}

	/**
	 * The registered reducers, by device identifier. Written once at startup, read from any
	 * thread.
	 */
	private final Map<String, RegisteredReducer> reducers = new ConcurrentHashMap<>();

	/**
	 * The {@code @When} entities that take commands, by their state. Written once at startup, read
	 * from any thread.
	 */
	private final Map<EntityState<?>, CommandTarget> targets = new ConcurrentHashMap<>();

	/**
	 * Entities that a reducer read outside its parameters and that were already reported. Only
	 * accessed under the registry lock.
	 */
	private final Set<EntityState<?>> reportedReads = new HashSet<>();

	@Inject
	DeviceMethods methods;

	@Inject
	DeviceModel model;

	@Inject
	DeviceRegistry registry;

	@Inject
	ChangeBus bus;

	@Inject
	TimeService time;

	/**
	 * Registers all reducers in one transaction. When it ends, the registry computes the
	 * {@code @When} entities from the initial states, so they have their values before the
	 * transports announce them. Then the reducers start to guard the commands.
	 *
	 * @param event the startup event
	 */
	void register(@Observes @Priority(REGISTRATION_PRIORITY) final StartupEvent event) {

		final var all = methods.matching(model, EntityDescriptor::isReducer);

		registry.transaction(() -> all.forEach(this::register));
		registry.guardCommands(this::check);
	}

	/**
	 * Touches the reducers that take the time, so each of them runs one step at the end of the
	 * tick. The tick runs in a transaction of the registry, so the steps see the values of this
	 * tick, and the {@code @When} entities follow at once. A reducer without time does not run on
	 * a tick, because nothing it reads has changed.
	 *
	 * @param tick the tick
	 */
	void onTick(@Observes final Tick tick) {
		reducers
			.values()
			.stream()
			.filter(RegisteredReducer::isTimed)
			.map(RegisteredReducer::state)
			.forEach(registry::touch);
	}

	/**
	 * Creates the state of one reducer with its initial value, registers it as an entity, and adds
	 * the reducer and its {@code @When} entities to the graph.
	 *
	 * @param method the reducer method with its invoker
	 */
	private void register(final DeviceMethod method) {

		final var descriptor = model.entity(method.address());
		final var initial = StateFactory.create(descriptor.reduction().initial(), time.now());
		final var state = new EntityState<Object>(descriptor, initial, registry, bus, time);
		final var inputs = inputsOf(descriptor);
		final var reducer = new RegisteredReducer(descriptor, state, inputs, method.invoker());

		reducers.put(descriptor.device().id(), reducer);
		registry.register(state);
		registry.compute(state, () -> step(reducer));

		projectionsOf(descriptor).forEach(projection -> project(reducer, projection));

		Log.debugf("Registered reducer %s with initial state %s", state.address(), initial);
	}

	/**
	 * Finds the entities a reducer takes.
	 *
	 * @param descriptor the descriptor of the state of the reducer
	 * @return The entities, by entity identifier
	 */
	private Map<String, EntityState<?>> inputsOf(final EntityDescriptor descriptor) {

		final var deviceId = descriptor
			.device()
			.id();

		return descriptor
			.reduction()
			.inputs()
			.stream()
			.distinct()
			.collect(toMap(identity(), entity -> entity(deviceId, entity)));
	}

	/**
	 * Finds the {@code @When} entities of the device of a reducer. A device has one reducer, so
	 * all of them show its state.
	 *
	 * @param descriptor the descriptor of the state of the reducer
	 * @return The descriptors of the {@code @When} entities
	 */
	private List<EntityDescriptor> projectionsOf(final EntityDescriptor descriptor) {

		final var device = descriptor.device();

		return model
			.entities()
			.stream()
			.filter(EntityDescriptor::hasWhen)
			.filter(entity -> device.equals(entity.device()))
			.toList();
	}

	/**
	 * Adds a {@code @When} entity to the graph. Its only dependency is the state of the reducer.
	 *
	 * @param reducer the registered reducer
	 * @param projection the descriptor of the {@code @When} entity
	 */
	private void project(final RegisteredReducer reducer, final EntityDescriptor projection) {

		final var deviceId = projection
			.device()
			.id();

		final var entity = entity(deviceId, projection.id());
		final var state = reducer.state();
		final var reads = Set.<EntityState<?>> of(state);

		registry.compute(entity, () -> new Success<>(projection.isOnIn(state.peek()), reads));

		if (isWritableEntity(entity)) {
			targets.put(entity, new CommandTarget(reducer, projection));
		}
	}

	/**
	 * Tries a command on the reducers before the registry commits it (a trial of the command). A
	 * command on a {@code @When} entity asks for a new state: {@code true} for the class in
	 * {@code @When}, {@code false} for the initial state. The trial runs the reducer once on this
	 * candidate, with the inputs as they would be after the command, and writes nothing. When the
	 * logic keeps the candidate, the command passes, and the candidate becomes the state before
	 * the registry fires the changes of the command. When the logic would leave the candidate at
	 * once, the command is refused, so the entity never shows a value that the logic takes back a
	 * moment later. The logic wins over the
	 * human, because it protects the device.
	 * <p>
	 * One command can set many {@code @When} entities of one reducer, for example from the panel.
	 * The reducer has one state, so all of them together ask for one candidate.
	 *
	 * @param values the entities of the command and their new values, already assigned
	 * @param source the source of the command
	 * @return Whether the command can be committed, with the new states to set before the commit
	 */
	private Trial check(final Map<EntityState<?>, Object> values, final String source) {

		// The commanded values of the @When entities, by the reducer whose state they show.

		final var commands = new LinkedHashMap<RegisteredReducer, Map<EntityDescriptor, Boolean>>();

		values.forEach((entity, value) -> Optional
			.ofNullable(targets.get(entity))
			.ifPresent(target -> commands
				.computeIfAbsent(target.reducer(), _ -> new LinkedHashMap<>())
				.put(target.projection(), (Boolean) value)));

		final var candidates = new LinkedHashMap<RegisteredReducer, Object>();

		for (final var entry : commands.entrySet()) {

			final var refusal = tryCommand(entry.getKey(), entry.getValue(), candidates);

			if (refusal.isPresent()) {
				return new Refused(refusal.get());
			}
		}

		return new Passed(() -> candidates.forEach((reducer, candidate) -> become(reducer, candidate, source)));
	}

	/**
	 * Tries the commands on one reducer. A command that the state already shows changes nothing,
	 * so a repeated "on" does not reset the time inside the state. A reducer that waits for a
	 * required input cannot decide, so the candidate passes, and the logic decides at the next
	 * step.
	 *
	 * @param reducer the registered reducer
	 * @param commands the commanded values, by the descriptor of the {@code @When} entity
	 * @param candidates the candidates that passed, by reducer, to add the new one to
	 * @return The reason of the refusal, empty when the commands pass
	 */
	private Optional<String> tryCommand(
		final RegisteredReducer reducer,
		final Map<EntityDescriptor, Boolean> commands,
		final Map<RegisteredReducer, Object> candidates) {

		final var current = reducer
			.state()
			.peek();

		final var changes = commands
			.entrySet()
			.stream()
			.filter(command -> !isShownIn(current, command))
			.toList();

		if (changes.isEmpty()) {
			return Optional.empty();
		}

		final var candidate = candidate(reducer, changes);

		if (candidate.isEmpty()) {
			return Optional.of(conflict(changes));
		}

		final var refusal = call(reducer, candidate.get()).flatMap(tracked -> refusal(candidate.get(), tracked));

		if (refusal.isEmpty()) {
			candidates.put(reducer, candidate.get());
		}

		return refusal;
	}

	/**
	 * Checks whether a state already shows the commanded value of a {@code @When} entity.
	 *
	 * @param state the state of the reducer
	 * @param command the {@code @When} entity and its commanded value
	 * @return True when the entity has this value in the state
	 */
	private static boolean isShownIn(final Object state, final Entry<EntityDescriptor, Boolean> command) {

		final var projection = command.getKey();
		final var on = command.getValue();

		return projection.isOnIn(state) == on;
	}

	/**
	 * Creates the state that the commands ask for. Each "on" asks for the class in its
	 * {@code @When}, and only "off" asks for the initial state. The candidate is the first of these
	 * states that shows all commanded values.
	 *
	 * @param reducer the registered reducer
	 * @param changes the commands that change the shown values
	 * @return The candidate, empty when no asked state shows all commanded values
	 */
	private Optional<Object> candidate(
		final RegisteredReducer reducer,
		final List<Entry<EntityDescriptor, Boolean>> changes) {

		final var asked = changes
			.stream()
			.filter(Entry::getValue)
			.map(Entry::getKey)
			.<Class<?>> map(EntityDescriptor::when)
			.distinct()
			.toList();

		final var types = asked.isEmpty() ? List.<Class<?>> of(reducer.initial()) : asked;
		final var now = time.now();

		return types
			.stream()
			.map(type -> StateFactory.create(type, now))
			.filter(state -> changes
				.stream()
				.allMatch(change -> isShownIn(state, change)))
			.findFirst();
	}

	/**
	 * Makes the reason of commands that ask for two states at once.
	 *
	 * @param changes the commands that change the shown values
	 * @return The reason for the user
	 */
	private static String conflict(final List<Entry<EntityDescriptor, Boolean>> changes) {

		final var commanded = changes
			.stream()
			.map(change -> change.getKey().id() + "=" + (change.getValue() ? "ON" : "OFF"))
			.collect(joining(", "));

		return "The command sets %s, but no state of the device logic shows all these values at once."
			.formatted(commanded);
	}

	/**
	 * Explains why the logic does not keep a candidate. The logic keeps it when the next state has
	 * the same class. The data inside the state can differ, for example a time.
	 *
	 * @param candidate the state the command asks for
	 * @param tracked the result of the reducer on the candidate
	 * @return The reason of the refusal, empty when the logic keeps the candidate
	 */
	private static Optional<String> refusal(final Object candidate, final Tracked<Object> tracked) {
		return switch (tracked) {
			case Success<Object> success when isSameState(candidate, success.value()) -> Optional.empty();
			case Success<Object> success -> Optional.of(leaves(candidate, success.value()));
			case Failure<Object> failure -> Optional.of(failed(failure.error()));
		};
	}

	/**
	 * Checks whether two states are the same state of the reducer.
	 *
	 * @param candidate the state the command asks for
	 * @param next the state the logic gives
	 * @return True when both have the same class
	 */
	private static boolean isSameState(final Object candidate, final Object next) {
		return candidate.getClass() == next.getClass();
	}

	/**
	 * Makes the reason of a command that the logic would take back.
	 *
	 * @param candidate the state the command asks for
	 * @param next the state the logic gives
	 * @return The reason for the user
	 */
	private static String leaves(final Object candidate, final Object next) {

		final var from = candidate
			.getClass()
			.getSimpleName();

		final var to = next
			.getClass()
			.getSimpleName();

		return "The device logic would change the state at once from %s to %s.".formatted(from, to);
	}

	/**
	 * Makes the reason of a command on which the logic failed.
	 *
	 * @param error the failure of the reducer
	 * @return The reason for the user
	 */
	private static String failed(final Exception error) {
		return "The device logic failed on this command: %s".formatted(error.getMessage());
	}

	/**
	 * Sets the state a command asked for, and computes at once the entities with {@code @When},
	 * because they read only the state. Runs before the registry fires the changes of the
	 * command, in the same transaction, so an observer of the commanded entity already sees the
	 * new state and all its entities. The other readers of the state wait for the end of the
	 * transaction.
	 *
	 * @param reducer the registered reducer
	 * @param candidate the state that passed the trial
	 * @param source the source of the command
	 */
	private void become(final RegisteredReducer reducer, final Object candidate, final String source) {

		final var state = reducer.state();

		state.updateRaw(candidate, source);
		registry.computeSoleReaders(state);
	}

	/**
	 * Finds a registered entity of a device.
	 *
	 * @param deviceId the device identifier
	 * @param entityId the entity identifier
	 * @return The entity
	 * @throws IllegalStateException when the entity is not registered, which the build prevents
	 */
	private EntityState<?> entity(final String deviceId, final String entityId) {

		final var address = new EntityAddress(deviceId, entityId);

		return registry
			.findEntity(address)
			.orElseThrow(() -> new IllegalStateException("Reducer input " + address + " is not registered."));
	}

	/**
	 * Runs one step of a reducer: the next state from the current state and the inputs. The step
	 * does not set the state, the graph does it. The step keeps the current state when the device
	 * still restores its values, when a required input has no value yet, or when the method fails
	 * or returns {@code null}.
	 *
	 * @param reducer the registered reducer
	 * @return The next state or the failure, with the static dependencies of the reducer
	 */
	private Tracked<Object> step(final RegisteredReducer reducer) {

		final var current = reducer
			.state()
			.peek();

		final var reads = reducer.reads();
		final var deviceId = reducer
			.descriptor()
			.device()
			.id();

		// The state from before the restart may still come. A step from the initial state could
		// start a pump that tripped before the restart.

		if (registry.isRestoring(deviceId)) {
			return new Success<>(current, reads);
		}

		return call(reducer, current)
			.map(tracked -> accept(reducer, tracked, reads))
			.orElseGet(() -> new Success<>(current, reads));
	}

	/**
	 * Calls the reducer method with a state and the current inputs. The call does not change
	 * anything, so the trial of a command uses it too, with a candidate instead of the current
	 * state. A {@code null} result is a failure.
	 *
	 * @param reducer the registered reducer
	 * @param current the state to give as the first argument
	 * @return The result of the call with the entities the body read, empty when a required input
	 *         has no value yet
	 */
	private Optional<Tracked<Object>> call(final RegisteredReducer reducer, final Object current) {

		if (reducer.isWaiting()) {
			return Optional.empty();
		}

		final var now = time.now();
		final var values = reducer
			.arguments()
			.stream()
			.map(argument -> switch (argument) {
				case Current _ -> current;
				case Input input -> valueOf(reducer, input);
				case Now _ -> now;
			})
			.toArray();

		final var state = reducer.state();
		final var tracked = ReadTracker.track(() -> reducer.invoker().invoke(null, values));

		if (tracked instanceof Success<Object> success && success.value() == null) {
			return Optional.of(new Failure<>(nullResult(state), success.reads()));
		}

		return Optional.of(tracked);
	}

	/**
	 * Returns the current value of an input of a reducer.
	 *
	 * @param reducer the registered reducer
	 * @param input the parameter with {@code @Entity}
	 * @return The value of the entity, {@code null} when it has no value yet
	 */
	private static Object valueOf(final RegisteredReducer reducer, final Input input) {
		return reducer
			.inputs()
			.get(input.entity())
			.peek();
	}

	/**
	 * Turns the result of a call into the result of a step.
	 *
	 * @param reducer the registered reducer
	 * @param tracked the result of the call
	 * @param reads the static dependencies of the reducer
	 * @return The next state or the failure, with the static dependencies
	 */
	private Tracked<Object> accept(
		final RegisteredReducer reducer,
		final Tracked<Object> tracked,
		final Set<EntityState<?>> reads) {

		return switch (tracked) {
			case Success<Object> success -> succeed(reducer, success, reads);
			case Failure<Object> failure -> fail(reducer.state(), failure.error(), reads);
		};
	}

	/**
	 * Accepts the next state of a successful step.
	 *
	 * @param reducer the registered reducer
	 * @param success the result of the call, with the entities the body read
	 * @param reads the static dependencies of the reducer
	 * @return The next state with the static dependencies
	 */
	private Tracked<Object> succeed(
		final RegisteredReducer reducer,
		final Success<Object> success,
		final Set<EntityState<?>> reads) {

		warnUndeclaredReads(reducer, success.reads());

		return new Success<>(success.value(), reads);
	}

	/**
	 * Reports a failed step. The state stays as it is.
	 *
	 * @param state the state of the reducer
	 * @param error the cause of the failure
	 * @param reads the static dependencies of the reducer
	 * @return The failure with the static dependencies
	 */
	private static Tracked<Object> fail(
		final EntityState<Object> state,
		final Exception error,
		final Set<EntityState<?>> reads) {

		Log.warnf(error, """
			Reducer %s failed, the state stays %s. The reducer runs again when one of its \
			inputs changes.""", state.address(), state.peek());

		return new Failure<>(error, reads);
	}

	/**
	 * Makes the error of a reducer that returned {@code null}.
	 *
	 * @param state the state of the reducer
	 * @return The error
	 */
	private static IllegalStateException nullResult(final EntityState<Object> state) {
		return new IllegalStateException("""
			Reducer %s returned null. Return the current state when nothing changes."""
			.formatted(state.address()));
	}

	/**
	 * Warns about each entity that the body of the reducer read and that is not a parameter. The
	 * framework does not run the reducer when such an entity changes, so the reducer can miss a
	 * change. Each entity is reported once, because the reducer can run every second.
	 *
	 * @param reducer the registered reducer
	 * @param bodyReads the entities the body of the method read
	 */
	private void warnUndeclaredReads(final RegisteredReducer reducer, final Set<EntityState<?>> bodyReads) {

		final var declared = reducer
			.inputs()
			.values();

		for (final var read : bodyReads) {

			final var isDeclared = declared.contains(read);
			final var isNew = !isDeclared && reportedReads.add(read);

			if (!isNew) {
				continue;
			}

			final var message = """
				Reducer %s read entity %s in its body. The reducer does not run again when \
				this entity changes. Add the entity as a parameter: @Entity("%s")."""
				.formatted(reducer.state().address(), read.address(), read.id());

			Log.warn(message);
		}
	}
}
