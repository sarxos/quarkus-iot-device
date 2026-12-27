package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.HaDotNames.ENTITY;
import static com.github.sarxos.ha.deployment.HaDotNames.INSTANT;
import static com.github.sarxos.ha.deployment.HaDotNames.POLICY_ANNOTATIONS;
import static com.github.sarxos.ha.deployment.HaDotNames.SAMPLING;
import static com.github.sarxos.ha.deployment.HaDotNames.WHEN;
import static com.github.sarxos.ha.deployment.ReducerStateScanner.findSubtypes;
import static com.github.sarxos.ha.deployment.ReducerStateScanner.isSealed;
import static com.github.sarxos.ha.deployment.utils.EntityItemUtils.isReducer;
import static com.github.sarxos.ha.deployment.utils.IndexUtils.findFieldsWith;
import static com.github.sarxos.ha.deployment.utils.TypeUtils.boxed;
import static com.github.sarxos.ha.runtime.EntityKind.BINARY_SENSOR;
import static com.github.sarxos.ha.runtime.EntityKind.SWITCH;
import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.toList;
import static java.util.stream.Collectors.toSet;
import static org.apache.commons.lang3.StringUtils.isBlank;

import java.lang.reflect.Modifier;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

import org.jboss.jandex.ClassInfo;
import org.jboss.jandex.FieldInfo;
import org.jboss.jandex.IndexView;
import org.jboss.jandex.MethodInfo;
import org.jboss.jandex.MethodParameterInfo;
import org.jboss.jandex.Type;

import com.github.sarxos.ha.deployment.errors.EntityTypeMismatchException;
import com.github.sarxos.ha.deployment.errors.InvalidReducerException;
import com.github.sarxos.ha.deployment.errors.InvalidWhenException;
import com.github.sarxos.ha.deployment.errors.ModelException;
import com.github.sarxos.ha.deployment.errors.UnknownEntityException;
import com.github.sarxos.ha.deployment.utils.EntityItemUtils;


/**
 * Checks the reducers and the {@code @When} entities at build time, so a wrong signature never
 * reaches the runtime. The dependencies of a reducer come from its parameters, so the rules can
 * check every input: that the entity exists, that its type matches, and that the reducer does not
 * read its own outputs.
 * <p>
 * The state of a reducer is an entity, so the entity rules already check that its identifier
 * is valid and unique. These rules check the rest, each device on its own. Only a device without
 * any problem gets its reducer registered, see {@link #valid(IndexView, List)}, so the other build
 * steps never see a broken reducer.
 */
final class ReducerRules {

	/**
	 * What the rules need to know about one device.
	 *
	 * @param deviceId the device identifier
	 * @param declaredReducers all reducers the device declares, a valid device declares one
	 * @param whens the {@code @When} entities of the device
	 * @param entities all entities of the device, by entity identifier
	 */
	private record DeviceReducers(
		String deviceId,
		List<ReducerBuildItem> declaredReducers,
		List<EntityBuildItem> whens,
		Map<String, EntityBuildItem> entities) {}

	private ReducerRules() {
		// Pure checks, nothing to keep between them.
	}

	/**
	 * Checks all reducers and {@code @When} annotations.
	 *
	 * @param index the index of the application
	 * @param entities the entities of all devices, the states of the reducers among them
	 * @return One exception per problem, empty when all is correct
	 */
	static List<ModelException> check(final IndexView index, final List<EntityBuildItem> entities) {

		final var orphans = checkOrphanWhens(index, entities);
		final var devices = devices(entities)
			.stream()
			.map(device -> checkDevice(index, device))
			.flatMap(List::stream);

		return Stream
			.concat(orphans, devices)
			.toList();
	}

	/**
	 * Returns the reducers of the devices without any problem. Other build steps use only these,
	 * so they never see a broken reducer.
	 *
	 * @param index the index of the application
	 * @param entities the entities of all devices, the states of the reducers among them
	 * @return The valid reducers, at most one per device
	 */
	static List<ReducerBuildItem> valid(final IndexView index, final List<EntityBuildItem> entities) {
		return devices(entities)
			.stream()
			.filter(device -> hasNoProblems(index, device))
			.map(DeviceReducers::declaredReducers)
			.flatMap(List::stream)
			.toList();
	}

	/**
	 * Checks whether a device passes all rules, so its reducer can be registered.
	 *
	 * @param index the index of the application
	 * @param device the device
	 * @return True when the rules find no problem in the device
	 */
	private static boolean hasNoProblems(final IndexView index, final DeviceReducers device) {

		final var problems = checkDevice(index, device);

		return problems.isEmpty();
	}

	/**
	 * Groups the reducers, the {@code @When} entities and the other entities by device. Only a
	 * device with a reducer or with {@code @When} needs the rules.
	 *
	 * @param entities the entities of all devices
	 * @return The devices that need the rules, in the order they were found
	 */
	private static List<DeviceReducers> devices(final List<EntityBuildItem> entities) {
		return entities
			.stream()
			.filter(entity -> isReducer(entity) || entity.hasWhen())
			.map(ReducerRules::deviceIdOf)
			.distinct()
			.map(id -> device(id, entities))
			.toList();
	}

	/**
	 * Collects what the rules need to know about one device.
	 *
	 * @param deviceId the device identifier
	 * @param entities the entities of all devices
	 * @return The reducers, the {@code @When} entities and all entities of the device
	 */
	private static DeviceReducers device(final String deviceId, final List<EntityBuildItem> entities) {

		final var deviceEntities = entities
			.stream()
			.filter(entity -> Objects.equals(deviceId, deviceIdOf(entity)))
			.toList();

		final var reducers = deviceEntities
			.stream()
			.filter(EntityItemUtils::isReducer)
			.map(ReducerBuildItem::new)
			.toList();

		final var whens = deviceEntities
			.stream()
			.filter(EntityBuildItem::hasWhen)
			.toList();

		final var byId = new LinkedHashMap<String, EntityBuildItem>();

		deviceEntities.forEach(entity -> byId.putIfAbsent(entity.id(), entity));

		return new DeviceReducers(deviceId, reducers, whens, byId);
	}

	/**
	 * Checks one device. A device with more than one reducer, or with a reducer of a wrong shape,
	 * gets only these problems, because the other rules need one reducer with a sealed state.
	 *
	 * @param index the index of the application
	 * @param device the device
	 * @return The problems of the device
	 */
	private static List<ModelException> checkDevice(final IndexView index, final DeviceReducers device) {

		final var reducers = device.declaredReducers();

		if (reducers.isEmpty()) {
			return checkWhensWithoutReducer(device);
		}

		if (reducers.size() > 1) {
			return List.of(tooMany(device));
		}

		final var reducer = reducers.getFirst();
		final var shape = checkShape(index, reducer);

		if (!shape.isEmpty()) {
			return shape;
		}

		final var problems = new ArrayList<ModelException>();

		problems.addAll(checkRecords(reducer));
		problems.addAll(checkNames(reducer));
		problems.addAll(checkInitial(index, reducer));
		problems.addAll(checkInputs(reducer, device));
		problems.addAll(checkWhens(index, reducer, device));

		return List.copyOf(problems);
	}

	/**
	 * Reports each {@code @When} of a device without a reducer.
	 *
	 * @param device the device
	 * @return One problem per {@code @When} entity
	 */
	private static List<ModelException> checkWhensWithoutReducer(final DeviceReducers device) {
		return device
			.whens()
			.stream()
			.<ModelException> map(when -> InvalidWhenException.noReducer(when.field(), device.deviceId()))
			.toList();
	}

	/**
	 * Reports a device with more than one reducer.
	 *
	 * @param device the device
	 * @return The problem
	 */
	private static ModelException tooMany(final DeviceReducers device) {

		final var methods = device
			.declaredReducers()
			.stream()
			.map(ReducerBuildItem::method)
			.toList();

		return InvalidReducerException.tooMany(device.deviceId(), methods);
	}

	/**
	 * Checks the shape of a reducer method: the modifiers, no policy of a sensor method, the name,
	 * the sealed state type, and the first parameter with the current state.
	 *
	 * @param index the index of the application
	 * @param reducer the reducer
	 * @return The problems of the shape
	 */
	private static List<ModelException> checkShape(final IndexView index, final ReducerBuildItem reducer) {

		final var method = reducer.method();
		final var flags = method.flags();
		final var problems = new ArrayList<ModelException>();

		// The framework calls the reducer through an ArC invoker, and an invoker cannot call a
		// private method.

		if (Modifier.isPrivate(flags)) {
			problems.add(InvalidReducerException.modifier(method, "private"));
		}

		// The reducer belongs to the device, so the framework calls it on the device instance.

		if (Modifier.isStatic(flags)) {
			problems.add(InvalidReducerException.modifier(method, "static"));
		}

		// The framework decides when a reducer runs, so @Sampling and @Computing make no sense here.

		POLICY_ANNOTATIONS
			.stream()
			.filter(method::hasDeclaredAnnotation)
			.map(policy -> InvalidReducerException.policy(method, policy.withoutPackagePrefix()))
			.forEach(problems::add);

		// The name is the name of the state for people, in logs and later in Home Assistant.

		if (isBlank(reducer.name())) {
			problems.add(InvalidReducerException.blankName(method));
		}

		// Only a sealed state type lets the compiler check that the reducer handles every state.
		// The next rules read the permitted subtypes, so they cannot run without it.

		if (!isSealed(index, reducer.stateType())) {
			problems.add(InvalidReducerException.notSealed(method));
			return List.copyOf(problems);
		}

		// The reducer computes the next state from the current one, which it gets as the first
		// parameter.

		if (!hasCurrentState(reducer)) {
			problems.add(InvalidReducerException.noCurrentState(method));
		}

		return List.copyOf(problems);
	}

	/**
	 * Checks whether the first parameter of the reducer takes the current state.
	 *
	 * @param reducer the reducer
	 * @return True when the first parameter has the state type
	 */
	private static boolean hasCurrentState(final ReducerBuildItem reducer) {

		final var method = reducer.method();

		if (method.parametersCount() == 0) {
			return false;
		}

		final var first = method
			.parameterType(0)
			.name();

		return Objects.equals(first, reducer.stateType());
	}

	/**
	 * Checks that each state is a record. The state goes to the broker and comes back after a
	 * restart, so the framework must know its data, and a record declares them.
	 *
	 * @param reducer the reducer
	 * @return One problem per state that is not a record
	 */
	private static List<ModelException> checkRecords(final ReducerBuildItem reducer) {
		return reducer
			.states()
			.stream()
			.filter(state -> !state.isRecord())
			.<ModelException> map(state -> InvalidReducerException.notRecord(reducer.method(), state.name()))
			.toList();
	}

	/**
	 * Checks that no two states have the same simple name. The name is the value of the state in
	 * Home Assistant, and the framework finds the state by it after a restart.
	 *
	 * @param reducer the reducer
	 * @return One problem per repeated name
	 */
	private static List<ModelException> checkNames(final ReducerBuildItem reducer) {

		final var statesByName = reducer
			.states()
			.stream()
			.collect(groupingBy(ClassInfo::simpleName, LinkedHashMap::new, mapping(ClassInfo::name, toList())));

		return statesByName
			.entrySet()
			.stream()
			.filter(entry -> entry.getValue().size() > 1)
			.<ModelException> map(entry -> InvalidReducerException
				.sameName(reducer.method(), entry.getKey(), entry.getValue()))
			.toList();
	}

	/**
	 * Checks that the initial state is a concrete state of the reducer that the framework can
	 * create.
	 *
	 * @param index the index of the application
	 * @param reducer the reducer
	 * @return The problems of the initial state
	 */
	private static List<ModelException> checkInitial(final IndexView index, final ReducerBuildItem reducer) {

		final var method = reducer.method();
		final var initial = reducer.initial();
		final var stateNames = reducer.stateNames();

		// The initial state must be a state the sealed type permits, and a class with instances.

		if (!stateNames.contains(initial)) {
			return List.of(InvalidReducerException.initialNotPermitted(method, initial, stateNames));
		}

		// The framework creates the initial state itself at start, so the class needs a constructor
		// without parameters or with one Instant (the time of the start).

		if (!isCreatable(index.getClassByName(initial))) {
			return List.of(InvalidReducerException.notCreatable(method, initial));
		}

		return List.of();
	}

	/**
	 * Checks whether the framework can create a state: it has a constructor without parameters or
	 * with one {@link Instant} parameter.
	 *
	 * @param state the class of the state
	 * @return True when the class has one of the two constructors
	 */
	static boolean isCreatable(final ClassInfo state) {
		return state
			.constructors()
			.stream()
			.anyMatch(ReducerRules::isStateConstructor);
	}

	/**
	 * Checks whether a constructor is one the framework can call.
	 *
	 * @param constructor the constructor
	 * @return True for a constructor without parameters or with one {@code Instant}
	 */
	private static boolean isStateConstructor(final MethodInfo constructor) {

		final var count = constructor.parametersCount();

		if (count == 0) {
			return true;
		}

		if (count > 1) {
			return false;
		}

		final var type = constructor
			.parameterType(0)
			.name();

		return Objects.equals(type, INSTANT);
	}

	/**
	 * Checks the parameters after the current state. Each one is an entity of the device with a
	 * matching type, or the time of the step.
	 *
	 * @param reducer the reducer
	 * @param device the device
	 * @return The problems of the inputs
	 */
	private static List<ModelException> checkInputs(final ReducerBuildItem reducer, final DeviceReducers device) {
		return reducer
			.method()
			.parameters()
			.stream()
			.skip(1)
			.map(parameter -> checkInput(parameter, reducer, device))
			.flatMap(Optional::stream)
			.toList();
	}

	/**
	 * Checks one input of a reducer.
	 *
	 * @param parameter the parameter
	 * @param reducer the reducer
	 * @param device the device
	 * @return The problem of the parameter, empty when the parameter is correct
	 */
	private static Optional<ModelException> checkInput(
		final MethodParameterInfo parameter,
		final ReducerBuildItem reducer,
		final DeviceReducers device) {

		final var annotation = parameter.declaredAnnotation(ENTITY);

		if (annotation == null) {
			return checkTime(parameter);
		}

		final var entityId = annotation
			.value()
			.asString();

		if (isOwnOutput(entityId, reducer, device)) {
			return Optional.of(InvalidReducerException.ownOutput(parameter, entityId));
		}

		final var entity = device
			.entities()
			.get(entityId);

		if (entity == null) {
			final var known = device
				.entities()
				.keySet();
			return Optional.of(UnknownEntityException.reducerInput(parameter, entityId, known));
		}

		return EntityTypes
			.valueOf(entity)
			.filter(actual -> !isSameType(parameter.type(), actual))
			.map(actual -> EntityTypeMismatchException.reducerInput(parameter, entityId, actual));
	}

	/**
	 * Checks a parameter without {@code @Entity}, which must be the time of the step.
	 *
	 * @param parameter the parameter
	 * @return The problem, empty when the parameter is an {@code Instant}
	 */
	private static Optional<ModelException> checkTime(final MethodParameterInfo parameter) {

		final var type = parameter
			.type()
			.name();

		if (Objects.equals(type, INSTANT)) {
			return Optional.empty();
		}

		return Optional.of(InvalidReducerException.unannotated(parameter));
	}

	/**
	 * Checks whether an entity is an output of the reducer: its state or a {@code @When} entity.
	 *
	 * @param entityId the identifier in {@code @Entity}
	 * @param reducer the reducer
	 * @param device the device
	 * @return True when the reducer itself sets the entity
	 */
	private static boolean isOwnOutput(final String entityId, final ReducerBuildItem reducer, final DeviceReducers device) {

		final var isState = Objects.equals(entityId, reducer.id());
		final var isProjection = device
			.whens()
			.stream()
			.map(EntityBuildItem::id)
			.anyMatch(entityId::equals);

		return isState || isProjection;
	}

	/**
	 * Checks whether a parameter can take the values of an entity. A primitive parameter takes the
	 * boxed type, so {@code double} takes {@code Double}.
	 *
	 * @param parameter the type of the parameter
	 * @param actual the value type of the entity
	 * @return True when the types match
	 */
	private static boolean isSameType(final Type parameter, final Type actual) {

		final var boxed = boxed(parameter);

		return Objects.equals(boxed.name(), actual.name());
	}

	/**
	 * Checks the {@code @When} entities of a device.
	 *
	 * @param index the index of the application
	 * @param reducer the reducer of the device
	 * @param device the device
	 * @return The problems of the {@code @When} entities
	 */
	private static List<ModelException> checkWhens(
		final IndexView index,
		final ReducerBuildItem reducer,
		final DeviceReducers device) {

		return device
			.whens()
			.stream()
			.map(when -> checkWhen(index, when, reducer))
			.flatMap(Optional::stream)
			.toList();
	}

	/**
	 * Checks one {@code @When} entity. A switch takes commands, and a command asks the reducer
	 * for a new state: the class in {@code @When} for "on", the initial state for "off". So the
	 * framework must be able to create the class, and the class must not be the initial state.
	 *
	 * @param index the index of the application
	 * @param when the entity with {@code @When}
	 * @param reducer the reducer of the device
	 * @return The problem, empty when the entity is correct
	 */
	private static Optional<ModelException> checkWhen(
		final IndexView index,
		final EntityBuildItem when,
		final ReducerBuildItem reducer) {

		final var field = when.field();
		final var kind = when.kind();

		if (kind != BINARY_SENSOR && kind != SWITCH) {
			final var annotation = when
				.annotation()
				.name()
				.withoutPackagePrefix();
			return Optional.of(InvalidWhenException.kind(field, annotation));
		}

		if (field.hasDeclaredAnnotation(SAMPLING)) {
			return Optional.of(InvalidWhenException.sampling(field));
		}

		final var state = when.when();
		final var stateType = reducer.stateType();
		final var stateNames = reducer.stateNames();
		final var subtypes = findSubtypes(index, stateType);

		if (!subtypes.contains(state)) {
			return Optional.of(InvalidWhenException.notPermitted(field, state, stateType, stateNames));
		}

		if (kind != SWITCH) {
			return Optional.empty();
		}

		if (Objects.equals(state, reducer.initial())) {
			return Optional.of(InvalidWhenException.initialSwitch(field, state));
		}

		final var isConcrete = stateNames.contains(state);

		if (!isConcrete || !isCreatable(index.getClassByName(state))) {
			return Optional.of(InvalidWhenException.notCreatable(field, state));
		}

		return Optional.empty();
	}

	/**
	 * Reports each {@code @When} on a field that is not an entity.
	 *
	 * @param index the index of the application
	 * @param entities the entities of all devices
	 * @return One problem per such field
	 */
	private static Stream<ModelException> checkOrphanWhens(final IndexView index, final List<EntityBuildItem> entities) {

		final var entityFields = entities
			.stream()
			.filter(EntityBuildItem::isFieldEntity)
			.map(EntityBuildItem::field)
			.map(ReducerRules::fieldKey)
			.collect(toSet());

		return findFieldsWith(index, List.of(WHEN))
			.filter(field -> !entityFields.contains(fieldKey(field)))
			.map(InvalidWhenException::notEntity);
	}

	/**
	 * Returns a key of a field that does not depend on the index view that gave the field.
	 *
	 * @param field the field
	 * @return The declaring class and the name of the field
	 */
	private static String fieldKey(final FieldInfo field) {
		return field.declaringClass().name() + "#" + field.name();
	}

	/**
	 * Returns the device identifier of an entity.
	 *
	 * @param entity the entity
	 * @return The device identifier
	 */
	private static String deviceIdOf(final EntityBuildItem entity) {
		return entity
			.device()
			.id();
	}
}
