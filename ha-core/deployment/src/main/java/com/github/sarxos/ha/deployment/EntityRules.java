package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.HaDotNames.STATE;
import static com.github.sarxos.ha.deployment.utils.EntityItemUtils.isNumericEntity;
import static com.github.sarxos.ha.deployment.utils.EntityItemUtils.isSensorEntity;
import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.toList;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.apache.commons.lang3.Range;
import org.jboss.jandex.IndexView;
import org.jboss.jandex.Type;

import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.deployment.errors.DuplicateEntityException;
import com.github.sarxos.ha.deployment.errors.EntityTypeMismatchException;
import com.github.sarxos.ha.deployment.errors.IncompatibleUnitException;
import com.github.sarxos.ha.deployment.errors.InvalidRangeException;
import com.github.sarxos.ha.deployment.errors.ModelException;


/**
 * Checks declarations of entities - value types, ranges of numbers, units of sensors and
 * unique identifiers within a device.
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

		valueType(entity).ifPresent(errors::add);

		if (isNumericEntity(entity)) {
			errors.addAll(range(entity, attributes));
		}
		if (isSensorEntity(entity)) {
			unit(entity, attributes).ifPresent(errors::add);
		}

		return errors.stream();
	}

	private static Optional<ModelException> valueType(final EntityBuildItem entity) {

		final var field = entity.field();
		final var type = field.type();
		final var kind = entity.kind();
		final var accepted = EntityTypes
			.valueOf(type, STATE)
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

		return Optional.of(EntityTypeMismatchException.field(field, annotation, valueTypes));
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

		final var declared = attributes.isInitialDeclared();

		if (!declared) {
			return false;
		}

		final var initial = attributes.initial();
		final var range = Range.of(attributes.min(), attributes.max());
		final var inside = range.contains(initial);

		return !inside;
	}

	private static Optional<ModelException> unit(final EntityBuildItem entity, final EntityAttributes attributes) {

		final var field = entity.field();
		final var deviceClass = attributes.sensorDeviceClass();
		final var unit = attributes.unit();

		if (deviceClass.accepts(unit)) {
			return Optional.empty();
		}

		return Optional.of(new IncompatibleUnitException(field, deviceClass, unit));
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
		final var fields = group
			.stream()
			.map(EntityBuildItem::field)
			.toList();

		return new DuplicateEntityException(deviceId, entityId, fields);
	}

	private static EntityAddress address(final EntityBuildItem entity) {

		final var device = entity.device();
		final var deviceId = device.id();
		final var entityId = entity.id();

		return new EntityAddress(deviceId, entityId);
	}
}
