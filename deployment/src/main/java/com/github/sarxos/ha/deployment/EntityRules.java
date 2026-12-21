package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.utils.EntityItemUtils.isNumericEntity;
import static com.github.sarxos.ha.deployment.utils.EntityItemUtils.isSensorEntity;
import static com.github.sarxos.ha.deployment.utils.IdUtils.isValidId;
import static java.util.function.Function.identity;
import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.toList;
import static java.util.stream.Collectors.toMap;
import static org.apache.commons.lang3.StringUtils.isBlank;

import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import org.apache.commons.lang3.Range;
import org.jboss.jandex.AnnotationTarget;
import org.jboss.jandex.IndexView;
import org.jboss.jandex.MethodInfo;
import org.jboss.jandex.Type;

import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.deployment.errors.AmbiguousEntityIdException;
import com.github.sarxos.ha.deployment.errors.DuplicateEntityException;
import com.github.sarxos.ha.deployment.errors.EntityTypeMismatchException;
import com.github.sarxos.ha.deployment.errors.IncompatibleUnitException;
import com.github.sarxos.ha.deployment.errors.InvalidEntityIdException;
import com.github.sarxos.ha.deployment.errors.InvalidEntityMethodException;
import com.github.sarxos.ha.deployment.errors.InvalidSamplingPeriodException;
import com.github.sarxos.ha.deployment.errors.InvalidRangeException;
import com.github.sarxos.ha.deployment.errors.ModelException;
import com.github.sarxos.ha.runtime.Names;


/**
 * Checks declarations of entities - value types, ranges of numbers, units and periods of sensors,
 * entity methods, and identifiers that are unique within a device and fit into Home Assistant.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class EntityRules {

	private EntityRules() {
		// Utility.
	}

	/**
	 * Checks all entities and returns all problems found.
	 *
	 * @param index the index holding the annotation classes
	 * @param entities the entities of all devices
	 * @return Problems found, empty when the entities are valid
	 */
	static List<ModelException> check(final IndexView index, final List<EntityBuildItem> entities) {

		final var declarations = entities
			.stream()
			.flatMap(entity -> check(index, entity));
		
		final var duplicates = duplicates(entities).stream();
		final var ids = ids(entities).stream();
		final var ambiguous = ambiguous(entities).stream();
		final var identifiers = Stream
			.of(duplicates, ids, ambiguous)
			.flatMap(identity());

		return Stream
			.concat(declarations, identifiers)
			.toList();
	}

	/**
	 * Checks that every entity identifier is made of lower case letters, digits and single
	 * underscores. The identifier comes from the field or method name in snake case, and it becomes
	 * part of MQTT topics and of entity identifiers in Home Assistant. A field or method that two
	 * devices share, for example in a mixin, gives one error.
	 *
	 * @param entities the entities of all devices
	 * @return One error per field or method with an invalid identifier
	 */
	private static List<ModelException> ids(final List<EntityBuildItem> entities) {
		return entities
			.stream()
			.filter(EntityRules::hasInvalidId)
			.collect(toMap(EntityBuildItem::target, EntityBuildItem::id, EntityRules::first, LinkedHashMap::new))
			.entrySet()
			.stream()
			.<ModelException> map(EntityRules::invalidId)
			.toList();
	}

	/**
	 * Checks that no two entities of different devices get the same identifier in Home Assistant.
	 * Home Assistant joins the device identifier and the entity identifier with an underscore, so
	 * device {@code tank} with entity {@code level_max} and device {@code tank_level} with entity
	 * {@code max} both give {@code tank_level_max}. Two entities of one device with the same
	 * identifier are duplicates, which {@link #duplicates(List)} reports.
	 *
	 * @param entities the entities of all devices
	 * @return One error per shared identifier
	 */
	private static List<ModelException> ambiguous(final List<EntityBuildItem> entities) {
		return entities
			.stream()
			.collect(groupingBy(EntityRules::objectId, LinkedHashMap::new, toList()))
			.entrySet()
			.stream()
			.filter(EntityRules::isAmbiguous)
			.<ModelException> map(EntityRules::ambiguity)
			.toList();
	}

	/**
	 * Returns the identifier of the entity in Home Assistant, without the component.
	 *
	 * @param entity the entity
	 * @return Object identifier, for example {@code tank_level_max}
	 */
	private static String objectId(final EntityBuildItem entity) {

		final var device = entity.device();
		final var deviceId = device.id();
		final var entityId = entity.id();

		return Names.objectId(deviceId, entityId);
	}

	/**
	 * Tells whether entities of more than one device share the identifier.
	 *
	 * @param group the shared identifier and the entities that have it
	 * @return True when the entities belong to more than one device
	 */
	private static boolean isAmbiguous(final Map.Entry<String, List<EntityBuildItem>> group) {

		final var devices = group
			.getValue()
			.stream()
			.map(EntityBuildItem::device)
			.map(DeviceClassBuildItem::id)
			.distinct()
			.count();

		return devices > 1;
	}

	/**
	 * Makes the error for entities of different devices that share an identifier.
	 *
	 * @param group the shared identifier and the entities that have it
	 * @return Error that names every entity
	 */
	private static AmbiguousEntityIdException ambiguity(final Map.Entry<String, List<EntityBuildItem>> group) {

		final var objectId = group.getKey();
		final var entities = group
			.getValue()
			.stream()
			.collect(toMap(EntityRules::address, EntityBuildItem::target, EntityRules::firstMember, LinkedHashMap::new));

		return new AmbiguousEntityIdException(objectId, entities);
	}

	/**
	 * Keeps the first of two members of the same entity. An entity of one device has two members
	 * only when it is a duplicate, which another rule reports.
	 *
	 * @param first the member found first
	 * @param second the member found later
	 * @return The first member
	 */
	private static AnnotationTarget firstMember(final AnnotationTarget first, final AnnotationTarget second) {
		return first;
	}

	/**
	 * Tells whether the entity identifier does not fit into topics and entity identifiers.
	 *
	 * @param entity the entity
	 * @return True when the identifier is invalid
	 */
	private static boolean hasInvalidId(final EntityBuildItem entity) {

		final var id = entity.id();
		final var valid = isValidId(id);

		return !valid;
	}

	/**
	 * Keeps the first of two identifiers of the same field or method. Both are equal, because the
	 * identifier comes from the member name.
	 *
	 * @param first the identifier found first
	 * @param second the identifier found later
	 * @return The first identifier
	 */
	private static String first(final String first, final String second) {
		return first;
	}

	/**
	 * Makes the error for a field or method with an invalid identifier.
	 *
	 * @param invalid the field or method, and its identifier
	 * @return Error that names the member and suggests a valid identifier
	 */
	private static InvalidEntityIdException invalidId(final Map.Entry<AnnotationTarget, String> invalid) {

		final var member = invalid.getKey();
		final var id = invalid.getValue();

		return new InvalidEntityIdException(member, id);
	}

	private static Stream<ModelException> check(final IndexView index, final EntityBuildItem entity) {

		final var errors = new ArrayList<ModelException>();
		final var annotation = entity.annotation();
		final var attributes = EntityAttributes.of(annotation, index);

		// Only a sensor can be a method. Other checks of such a method would only add noise.

		if (entity.isMethod() && !isSensorEntity(entity)) {
			return Stream.of(notSensor(entity));
		}
		if (entity.isMethod()) {
			errors.addAll(method(entity.method()));
		}

		valueType(entity).ifPresent(errors::add);

		if (isNumericEntity(entity)) {
			errors.addAll(range(entity, attributes));
		}
		if (isSensorEntity(entity)) {
			unit(entity, attributes).ifPresent(errors::add);
			period(entity, attributes).ifPresent(errors::add);
		}

		return errors.stream();
	}

	private static ModelException notSensor(final EntityBuildItem entity) {

		final var method = entity.method();
		final var annotation = entity
			.annotation()
			.name()
			.local();

		return InvalidEntityMethodException.notSensor(method, annotation);
	}

	/**
	 * Checks that the framework can call a sensor method - without arguments, and not private, so
	 * the generated invoker can reach it.
	 */
	private static List<ModelException> method(final MethodInfo method) {

		final var errors = new ArrayList<ModelException>();

		if (method.parametersCount() > 0) {
			errors.add(InvalidEntityMethodException.withParameters(method));
		}
		if (isPrivate(method)) {
			errors.add(InvalidEntityMethodException.privateMethod(method));
		}

		return errors;
	}

	private static boolean isPrivate(final MethodInfo method) {
		return Modifier.isPrivate(method.flags());
	}

	/**
	 * Checks the period of a sensor method. A sensor method with a period must have a valid one. A
	 * sensor method without a period is a computed sensor. The period of a field is checked by
	 * {@link SamplingEntityRules}.
	 */
	private static Optional<ModelException> period(final EntityBuildItem entity, final EntityAttributes attributes) {

		final var every = attributes.every();
		final var isDeclared = !isBlank(every);

		// The period of a field belongs to a sampling entity, which SamplingEntityRules checks.

		if (entity.isField()) {
			return Optional.empty();
		}

		if (!isDeclared) {
			return Optional.empty();
		}

		final var method = entity.method();
		final var period = SamplingPeriods.parse(every);

		if (period.isPresent()) {
			return Optional.empty();
		}

		return Optional.of(InvalidSamplingPeriodException.invalid(method, every));
	}

	private static Optional<ModelException> valueType(final EntityBuildItem entity) {

		final var kind = entity.kind();
		final var accepted = EntityTypes
			.valueOf(entity)
			.map(EntityRules::typeName)
			.filter(kind::accepts);

		if (accepted.isPresent()) {
			return Optional.empty();
		}

		final var annotation = entity
			.annotation()
			.name()
			.local();
		
		final var valueTypes = kind.valueTypes();

		if (entity.isMethod()) {
			return Optional.of(EntityTypeMismatchException.method(entity.method(), annotation, valueTypes));
		}

		return Optional.of(EntityTypeMismatchException.field(entity.field(), annotation, valueTypes));
	}

	/**
	 * Checks the range, the step and the declared initial value of a number. When one of the limits
	 * is not a finite number, the other checks of the range make no sense and are skipped.
	 *
	 * @param entity the number
	 * @param attributes the attributes of the number
	 * @return Errors, empty when the number is correct
	 */
	private static List<ModelException> range(final EntityBuildItem entity, final EntityAttributes attributes) {

		final var field = entity.field();
		final var min = attributes.min();
		final var max = attributes.max();
		final var step = attributes.step();
		final var errors = new ArrayList<ModelException>();
		final var isRangeFinite = Double.isFinite(min) && Double.isFinite(max);
		final var isStepValid = Double.isFinite(step) && step > 0;

		if (!isRangeFinite) {
			errors.add(InvalidRangeException.limitNotFinite(field, min, max));
		} else if (min > max) {
			errors.add(InvalidRangeException.minAboveMax(field, min, max));
		} else if (isInitialOutside(attributes)) {
			final var initial = attributes.initial();
			errors.add(InvalidRangeException.initialOutside(field, initial, min, max));
		}
		if (!isStepValid) {
			errors.add(InvalidRangeException.stepNotPositive(field, step));
		}

		return errors;
	}

	/**
	 * Tells whether the annotation declares an initial value outside the range. A number without a
	 * declared initial value may get one from the configuration, which is known only at runtime,
	 * so the runtime checks such a number.
	 *
	 * @param attributes the attributes of a number with min not above max
	 * @return True when the declared initial value is below min or above max
	 */
	private static boolean isInitialOutside(final EntityAttributes attributes) {

		final var isDeclared = attributes.isInitialDeclared();

		if (!isDeclared) {
			return false;
		}

		final var initial = attributes.initial();
		final var range = Range.of(attributes.min(), attributes.max());
		final var inside = range.contains(initial);

		return !inside;
	}

	private static Optional<ModelException> unit(final EntityBuildItem entity, final EntityAttributes attributes) {

		final var sensor = entity.target();
		final var deviceClass = attributes.sensorDeviceClass();
		final var unit = attributes.unit();

		if (deviceClass.accepts(unit)) {
			return Optional.empty();
		}

		return Optional.of(new IncompatibleUnitException(sensor, deviceClass, unit));
	}

	private static String typeName(final Type type) {
		return type
			.name()
			.toString();
	}

	private static List<ModelException> duplicates(final List<EntityBuildItem> entities) {
		return entities
			.stream()
			.collect(groupingBy(EntityRules::address, LinkedHashMap::new, toList()))
			.values()
			.stream()
			.filter(EntityRules::isDuplicated)
			.<ModelException> map(EntityRules::duplicate)
			.toList();
	}

	private static boolean isDuplicated(final List<EntityBuildItem> group) {
		return group.size() > 1;
	}

	private static DuplicateEntityException duplicate(final List<EntityBuildItem> group) {

		final var first = group.getFirst();
		final var device = first.device();
		final var deviceId = device.id();
		final var entityId = first.id();
		final var members = group
			.stream()
			.map(EntityBuildItem::target)
			.toList();

		return new DuplicateEntityException(deviceId, entityId, members);
	}

	private static EntityAddress address(final EntityBuildItem entity) {

		final var device = entity.device();
		final var deviceId = device.id();
		final var entityId = entity.id();

		return new EntityAddress(deviceId, entityId);
	}
}
