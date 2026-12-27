package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.HaDotNames.CHANGED;
import static java.util.stream.Collectors.groupingBy;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.jboss.jandex.Type;

import com.github.sarxos.ha.api.Entity;
import com.github.sarxos.ha.deployment.errors.EntityTypeMismatchException;
import com.github.sarxos.ha.deployment.errors.ModelException;
import com.github.sarxos.ha.deployment.errors.UnknownEntityException;


/**
 * Checks that every observer qualified with {@link Entity} can be called.
 * The entity must exist, and the change type must match its value type.
 */
final class ObserverRules {

	private ObserverRules() {
		// Utility.
	}

	/**
	 * Checks all observers and returns every problem found, not only the first one.
	 *
	 * @param observers the observers qualified with an entity
	 * @param entities the entities of all devices
	 * @return Problems found, empty when every observer can be called
	 */
	static List<ModelException> check(
		final List<EntityObserverBuildItem> observers,
		final List<EntityBuildItem> entities) {

		final var byId = entities
			.stream()
			.collect(groupingBy(EntityBuildItem::id));

		return observers
			.stream()
			.map(observer -> checkObserver(observer, byId))
			.flatMap(Optional::stream)
			.toList();
	}

	/**
	 * Checks that the entity of one observer exists, and that the observer takes its type of value.
	 *
	 * @param observer the observer
	 * @param byId the entities of all devices by identifier
	 * @return Error, empty when the observer can be called
	 */
	private static Optional<ModelException> checkObserver(
		final EntityObserverBuildItem observer,
		final Map<String, List<EntityBuildItem>> byId) {

		final var parameter = observer.parameter();
		final var entityId = observer.entityId();
		final var candidates = byId.get(entityId);

		// The map has a key only for identifiers that some device declares. No candidates means
		// that no device has an entity with this identifier, usually because of a typo.

		if (candidates == null) {
			final var known = knownIds(byId);
			return Optional.of(UnknownEntityException.observer(parameter, entityId, known));
		}

		final var parameterType = parameter.type();
		final var observed = EntityTypes.valueOf(parameterType, CHANGED);

		// A wildcard or a raw Changed receives the changes of any value type.

		if (observed.isEmpty()) {
			return Optional.empty();
		}

		final var observedType = observed.get();
		final var actualTypes = candidates
			.stream()
			.map(EntityTypes::valueOf)
			.flatMap(Optional::stream)
			.toList();

		final var callable = isCallable(observedType, actualTypes);

		if (callable) {
			return Optional.empty();
		}

		final var actualType = actualTypes.getFirst();

		return Optional.of(EntityTypeMismatchException.observer(parameter, entityId, observedType, actualType));
	}

	/**
	 * Checks whether an observer of the given value type receives the changes of an entity. It is
	 * true when one of the entities has the observed value type. Types are compared by name, so
	 * type annotations do not matter.
	 * <p>
	 * It is also true when no entity has a readable value type, for example a raw {@code State}.
	 * Entity rules report such entities, so this check does not report them again.
	 *
	 * @param observed value type in the observed event parameter
	 * @param actualTypes value types of all entities with the observed identifier
	 * @return True when the observer is called on a change
	 */
	private static boolean isCallable(final Type observed, final List<Type> actualTypes) {

		if (actualTypes.isEmpty()) {
			return true;
		}

		final var observedName = observed.name();

		return actualTypes
			.stream()
			.map(Type::name)
			.anyMatch(observedName::equals);
	}

	private static List<String> knownIds(final Map<String, List<EntityBuildItem>> byId) {
		return byId
			.keySet()
			.stream()
			.sorted()
			.toList();
	}
}
