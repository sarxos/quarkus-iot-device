package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.utils.EntityItemUtils.isNumericEntity;
import static com.github.sarxos.ha.deployment.utils.EntityItemUtils.isSensorEntity;
import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.toList;
import static org.apache.commons.lang3.StringUtils.isBlank;

import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.apache.commons.lang3.Range;
import org.jboss.jandex.IndexView;
import org.jboss.jandex.MethodInfo;
import org.jboss.jandex.Type;

import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.deployment.errors.DuplicateEntityException;
import com.github.sarxos.ha.deployment.errors.EntityTypeMismatchException;
import com.github.sarxos.ha.deployment.errors.IncompatibleUnitException;
import com.github.sarxos.ha.deployment.errors.InvalidEntityMethodException;
import com.github.sarxos.ha.deployment.errors.InvalidSamplingPeriodException;
import com.github.sarxos.ha.deployment.errors.InvalidRangeException;
import com.github.sarxos.ha.deployment.errors.ModelException;


/**
 * Checks declarations of entities - value types, ranges of numbers, units and periods of sensors,
 * entity methods and unique identifiers within a device.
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

		return Stream
			.concat(declarations, duplicates)
			.toList();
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

	private static List<ModelException> range(final EntityBuildItem entity, final EntityAttributes attributes) {

		final var field = entity.field();
		final var min = attributes.min();
		final var max = attributes.max();
		final var step = attributes.step();
		final var errors = new ArrayList<ModelException>();

		if (min > max) {
			errors.add(InvalidRangeException.minAboveMax(field, min, max));
		} else if (isInitialOutside(attributes)) {
			final var initial = attributes.initial();
			errors.add(InvalidRangeException.initialOutside(field, initial, min, max));
		}
		if (step <= 0) {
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
