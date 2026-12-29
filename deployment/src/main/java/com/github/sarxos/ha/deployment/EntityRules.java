package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.api.Units.DEGREE;
import static com.github.sarxos.ha.api.Units.isAngle;
import static com.github.sarxos.ha.api.Units.isDegreeUnit;
import static com.github.sarxos.ha.api.Units.normalize;
import static com.github.sarxos.ha.deployment.EntityScanner.isEntity;
import static com.github.sarxos.ha.deployment.HaDotNames.POLICY_ANNOTATIONS;
import static com.github.sarxos.ha.deployment.utils.EntityItemUtils.isNumericEntity;
import static com.github.sarxos.ha.deployment.utils.EntityItemUtils.isReadOnlyEntity;
import static com.github.sarxos.ha.deployment.utils.EntityItemUtils.isReducer;
import static com.github.sarxos.ha.deployment.utils.EntityItemUtils.isSensorEntity;
import static com.github.sarxos.ha.deployment.utils.IdUtils.isValidId;
import static com.github.sarxos.ha.deployment.utils.IndexUtils.findAnnotations;
import static com.github.sarxos.ha.deployment.utils.StreamUtils.concat;
import static com.github.sarxos.ha.deployment.utils.TypeUtils.isStringType;
import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.toList;
import static java.util.stream.Collectors.toMap;

import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.apache.commons.lang3.Range;
import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.AnnotationTarget;
import org.jboss.jandex.IndexView;
import org.jboss.jandex.MethodInfo;
import org.jboss.jandex.Type;

import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.api.SensorDeviceClass;
import com.github.sarxos.ha.api.StateClass;
import com.github.sarxos.ha.api.Units;
import com.github.sarxos.ha.deployment.errors.AmbiguousEntityIdException;
import com.github.sarxos.ha.deployment.errors.DuplicateEntityException;
import com.github.sarxos.ha.deployment.errors.EntityTypeMismatchException;
import com.github.sarxos.ha.deployment.errors.IncompatibleDeviceClassException;
import com.github.sarxos.ha.deployment.errors.IncompatibleStateClassException;
import com.github.sarxos.ha.deployment.errors.IncompatibleUnitException;
import com.github.sarxos.ha.deployment.errors.InvalidEntityIdException;
import com.github.sarxos.ha.deployment.errors.InvalidEntityMethodException;
import com.github.sarxos.ha.deployment.errors.InvalidIconException;
import com.github.sarxos.ha.deployment.errors.InvalidSamplingPeriodException;
import com.github.sarxos.ha.deployment.errors.InvalidRangeException;
import com.github.sarxos.ha.deployment.errors.ModelException;
import com.github.sarxos.ha.deployment.errors.SensorPolicyException;
import com.github.sarxos.ha.runtime.Names;


/**
 * Checks declarations of entities - value types, ranges of numbers, units, device classes,
 * entity methods and their policies, and identifiers that are unique within a device and fit into
 * Home Assistant.
 */
final class EntityRules {

	/**
	 * Icon as {@code prefix:name}, without white space, for example {@code mdi:memory}. The prefix
	 * is the set of icons. Home Assistant has {@code mdi}, and a user can install other sets, so
	 * any prefix is valid. A name alone, for example {@code memory}, is not.
	 */
	private static final Pattern VALID_ICON_PATTERN = Pattern.compile("[^\\s:]+:[^\\s:]+");

	private EntityRules() {
		// Utility.
	}

	/**
	 * Checks all entities and returns all problems found.
	 *
	 * @param index the index holding the annotation classes
	 * @param entities the entities of all devices
	 * @param units the units from the configuration, accepted for every device class
	 * @return Problems found, empty when the entities are valid
	 */
	static List<ModelException> check(
		final IndexView index,
		final List<EntityBuildItem> entities,
		final Set<String> units) {

		final var declarations = entities
			.stream()
			.flatMap(entity -> checkEntity(index, entity, units));
		final var duplicates = checkDuplicates(entities).stream();
		final var ids = checkIds(entities).stream();
		final var ambiguous = checkAmbiguousIds(entities).stream();
		final var orphans = checkOrphanPolicies(index).stream();

		return concat(declarations, duplicates, ids, ambiguous, orphans).toList();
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
	private static List<ModelException> checkIds(final List<EntityBuildItem> entities) {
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
	 * identifier are duplicates, which {@link #checkDuplicates(List)} reports.
	 *
	 * @param entities the entities of all devices
	 * @return One error per shared identifier
	 */
	private static List<ModelException> checkAmbiguousIds(final List<EntityBuildItem> entities) {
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
	 * Checks whether entities of more than one device share the identifier.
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
	 * Checks whether the entity identifier does not fit into topics and entity identifiers.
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

	/**
	 * Checks the declaration of one entity. The state of a reducer has its own rules, see
	 * {@link ReducerRules}, so here it gets only the checks of all entities: a valid and unique
	 * identifier.
	 *
	 * @param index the index holding the annotation classes
	 * @param entity the entity
	 * @param units the units from the configuration, accepted for every device class
	 * @return The problems of the declaration
	 */
	private static Stream<ModelException> checkEntity(
		final IndexView index,
		final EntityBuildItem entity,
		final Set<String> units) {

		if (isReducer(entity)) {
			return Stream.empty();
		}

		final var errors = new ArrayList<ModelException>();
		final var annotation = entity.annotation();
		final var attributes = EntityAttributes.of(annotation, index);

		// Only a read-only entity can be a method. Other checks of such a method would only add
		// noise.

		if (entity.isMethodEntity() && !isReadOnlyEntity(entity)) {
			return Stream.of(notReadOnly(entity));
		}
		if (entity.isMethodEntity()) {
			errors.addAll(checkMethod(entity.method()));
			checkPolicy(entity.method()).ifPresent(errors::add);
		}

		checkValueType(entity).ifPresent(errors::add);
		checkIcon(entity, attributes).ifPresent(errors::add);

		if (isNumericEntity(entity)) {
			final var deviceClass = attributes
				.numericDeviceClass()
				.sensorClass();

			errors.addAll(checkRange(entity, attributes));
			checkUnit(entity, attributes, deviceClass, units).ifPresent(errors::add);
		}

		if (isSensorEntity(entity)) {
			final var sensorDeviceClass = attributes.sensorDeviceClass();

			checkUnit(entity, attributes, sensorDeviceClass, units).ifPresent(errors::add);
			checkDeviceClassType(entity, attributes).ifPresent(errors::add);
			checkStateClass(entity, attributes).ifPresent(errors::add);
			checkAngle(entity, attributes).ifPresent(errors::add);
		}

		return errors.stream();
	}

	private static ModelException notReadOnly(final EntityBuildItem entity) {

		final var method = entity.method();
		final var annotation = entity
			.annotation()
			.name()
			.local();

		return InvalidEntityMethodException.notReadOnly(method, annotation);
	}

	/**
	 * Checks that the framework can call a sensor method - without arguments, and not private, so
	 * the generated invoker can reach it.
	 *
	 * @param method the sensor method
	 * @return Errors, empty when the framework can call the method
	 */
	private static List<ModelException> checkMethod(final MethodInfo method) {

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
	 * Checks the policy of a sensor method. The method must have exactly one policy:
	 * {@code @Sampling} with a positive period, or {@code @Computing}. The policy of a field is
	 * checked by {@link SamplingEntityRules}.
	 *
	 * @param method the sensor method
	 * @return Error, empty when the policy is valid
	 */
	private static Optional<ModelException> checkPolicy(final MethodInfo method) {

		final var isSampling = SensorPolicies.isSampling(method);
		final var isComputing = SensorPolicies.isComputing(method);

		if (isSampling && isComputing) {
			return Optional.of(SensorPolicyException.both(method));
		}
		if (isComputing) {
			return Optional.empty();
		}
		if (!isSampling) {
			return Optional.of(SensorPolicyException.missing(method));
		}

		final var every = SensorPolicies
			.every(method)
			.orElseThrow();
		final var period = SamplingPeriods.parse(every);

		if (period.isPresent()) {
			return Optional.empty();
		}

		return Optional.of(InvalidSamplingPeriodException.invalid(method, every));
	}

	/**
	 * Checks that each policy annotation in the application stands next to an entity annotation.
	 * Without one, the framework would ignore the policy silently. A policy next to an entity
	 * annotation of a class that is no device is reported by the rule for such entities.
	 *
	 * @param index the index of the application
	 * @return One error per field or method with a policy and without an entity annotation
	 */
	private static List<ModelException> checkOrphanPolicies(final IndexView index) {
		return findAnnotations(index, POLICY_ANNOTATIONS)
			.filter(EntityRules::isOrphan)
			.<ModelException> map(EntityRules::orphan)
			.toList();
	}

	/**
	 * Checks whether the policy annotation stands on a member without an entity annotation.
	 *
	 * @param policy the policy annotation
	 * @return True when the member declares no entity
	 */
	private static boolean isOrphan(final AnnotationInstance policy) {

		final var isEntity = isEntity(policy.target());

		return !isEntity;
	}

	/**
	 * Makes the error for a policy annotation without an entity annotation.
	 *
	 * @param policy the policy annotation
	 * @return Error that names the member and the policy
	 */
	private static SensorPolicyException orphan(final AnnotationInstance policy) {

		final var target = policy.target();
		final var name = policy
			.name()
			.local();

		return SensorPolicyException.withoutEntity(target, name);
	}

	/**
	 * Checks that the entity has a type of value that its annotation accepts.
	 *
	 * @param entity the entity
	 * @return Error, empty when the type is correct
	 */
	private static Optional<ModelException> checkValueType(final EntityBuildItem entity) {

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

		if (entity.isMethodEntity()) {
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
	private static List<ModelException> checkRange(final EntityBuildItem entity, final EntityAttributes attributes) {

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
	 * Checks whether the annotation declares an initial value outside the range. A number without a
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

	/**
	 * Checks that the icon has the form that Home Assistant accepts. The build does not know which
	 * icons exist, so it does not find a typo in the name.
	 *
	 * @param entity the entity
	 * @param attributes the attributes of the entity
	 * @return Error, empty when the icon is correct or not set
	 */
	private static Optional<ModelException> checkIcon(final EntityBuildItem entity, final EntityAttributes attributes) {

		final var icon = attributes.icon();

		// An entity without an icon is fine, Home Assistant picks one.

		if (icon.isEmpty()) {
			return Optional.empty();
		}

		final var matcher = VALID_ICON_PATTERN.matcher(icon);
		final var isIconValid = matcher.matches();

		// Home Assistant refuses the whole entity when its icon has a wrong form, so the entity
		// would be missing there.

		if (isIconValid) {
			return Optional.empty();
		}

		// The field or method with the entity annotation. The message names it, so the author of the
		// device knows where to look.

		final var member = entity.target();

		return Optional.of(new InvalidIconException(member, icon));
	}

	/**
	 * Checks that the device class of a sensor or a number accepts its unit. Both have the same units
	 * in Home Assistant, so the class of a number is checked as the class of a sensor.
	 *
	 * @param entity the sensor or the number
	 * @param attributes the attributes of the entity
	 * @param deviceClass the device class with the list of units
	 * @param units the units from the configuration, accepted for every device class
	 * @return Error, empty when the unit is correct
	 */
	private static Optional<ModelException> checkUnit(
		final EntityBuildItem entity,
		final EntityAttributes attributes,
		final SensorDeviceClass deviceClass,
		final Set<String> units) {

		final var member = entity.target();
		final var unit = attributes.unit();

		if (deviceClass.accepts(unit)) {
			return Optional.empty();
		}

		// Home Assistant may already support a unit that is still missing from our list. Such a unit
		// can be added in the configuration, and then it is valid for every device class except the
		// ones with a text, for example a date, which never have a unit.

		if (!deviceClass.isText() && isUnitOneOf(unit, units)) {
			return Optional.empty();
		}

		return Optional.of(new IncompatibleUnitException(member, deviceClass, unit));
	}

	/**
	 * Checks whether the unit is one of the given units. The prefix micro of the unit can be the micro
	 * sign or the Greek letter mu, because both look the same. The given units always have the Greek
	 * letter.
	 *
	 * @param unit the unit of the entity
	 * @param units the units after {@link Units#normalize(String)}
	 * @return True when the unit is one of them
	 */
	private static boolean isUnitOneOf(final String unit, final Set<String> units) {

		final var normalized = normalize(unit);

		return units.contains(normalized);
	}

	/**
	 * Checks that a sensor has the value type that its device class requires. For example, a
	 * temperature is a number, so {@code deviceClass = TEMPERATURE} on a {@code State<String>} is an
	 * error. A timestamp is a text, so {@code deviceClass = TIMESTAMP} on a {@code State<Double>} is
	 * an error too.
	 *
	 * @param entity the sensor
	 * @param attributes the attributes of the sensor
	 * @return Error, empty when the value type is correct
	 */
	private static Optional<ModelException> checkDeviceClassType(
		final EntityBuildItem entity,
		final EntityAttributes attributes) {

		final var declaredType = EntityTypes.valueOf(entity);

		// A sensor without a value type, for example a method that returns void, is reported by the
		// check of value types.

		if (declaredType.isEmpty()) {
			return Optional.empty();
		}

		final var sensor = entity.target();
		final var sensorDeviceClass = attributes.sensorDeviceClass();
		final var valueType = declaredType.get();
		final var isTextValue = isStringType(valueType);

		// Home Assistant cannot read a date or a timestamp from a number.

		if (sensorDeviceClass.isText() && !isTextValue) {
			return Optional.of(IncompatibleDeviceClassException.textExpected(sensor, sensorDeviceClass, valueType));
		}

		// Home Assistant refuses every value of such a sensor, where its device class is numeric but
		// the corresponding value type is textual.

		if (sensorDeviceClass.isNumeric() && isTextValue) {
			return Optional.of(IncompatibleDeviceClassException.numberExpected(sensor, sensorDeviceClass, valueType));
		}

		return Optional.empty();
	}

	/**
	 * Checks that a sensor with a text, for example a date, has no state class. The state class turns
	 * on statistics in Home Assistant, and they need numbers.
	 *
	 * @param entity the sensor
	 * @param attributes the attributes of the sensor
	 * @return Error, empty when the state class is correct
	 */
	private static Optional<ModelException> checkStateClass(
		final EntityBuildItem entity,
		final EntityAttributes attributes) {

		final var sensor = entity.target();
		final var sensorDeviceClass = attributes.sensorDeviceClass();
		final var sensorStateClass = attributes.stateClass();
		final var hasStateClass = sensorStateClass != StateClass.NONE;

		// Home Assistant would only write a warning to its log, where the author may never look.

		if (sensorDeviceClass.isText() && hasStateClass) {
			return Optional.of(IncompatibleDeviceClassException.stateClass(sensor, sensorDeviceClass, sensorStateClass));
		}

		return Optional.empty();
	}

	/**
	 * Checks that a sensor of an angle has correct statistics. An angle needs its own state class,
	 * because the mean of 359 and 1 degrees is 0, and an arithmetic mean gives 180.
	 *
	 * @param entity the sensor
	 * @param attributes the attributes of the sensor
	 * @return Error, empty when the state class and the unit are correct
	 */
	private static Optional<ModelException> checkAngle(
		final EntityBuildItem entity,
		final EntityAttributes attributes) {

		final var sensor = entity.target();
		final var sensorDeviceClass = attributes.sensorDeviceClass();
		final var sensorStateClass = attributes.stateClass();
		final var unit = attributes.unit();
		final var isWindDirection = sensorDeviceClass == SensorDeviceClass.WIND_DIRECTION;
		final var hasStateClass = sensorStateClass != StateClass.NONE;
		final var isAngle = isAngle(sensorStateClass);

		// Home Assistant would only write a warning to its log, and the statistics would show a wrong
		// direction of the wind. The state class is optional. Without it Home Assistant makes no
		// statistics, so nothing can be wrong there, and only a declared state class is checked.

		if (isWindDirection && hasStateClass && !isAngle) {
			return Optional.of(IncompatibleStateClassException.angleExpected(sensor, sensorDeviceClass, sensorStateClass));
		}

		// Home Assistant refuses the whole sensor when the angle is not in degrees.

		if (isAngle && !isDegreeUnit(unit)) {
			return Optional.of(IncompatibleStateClassException.unitExpected(sensor, sensorStateClass, DEGREE));
		}

		return Optional.empty();
	}

	private static String typeName(final Type type) {
		return type
			.name()
			.toString();
	}

	/**
	 * Checks that no two entities of one device have the same identifier.
	 *
	 * @param entities the entities of all devices
	 * @return One error per repeated identifier
	 */
	private static List<ModelException> checkDuplicates(final List<EntityBuildItem> entities) {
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
