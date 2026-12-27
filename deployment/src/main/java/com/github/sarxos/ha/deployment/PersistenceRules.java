package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.EntityScanner.isEntity;
import static com.github.sarxos.ha.deployment.HaDotNames.ENTITY_ANNOTATIONS;
import static com.github.sarxos.ha.deployment.HaDotNames.PERSISTENCE_ANNOTATIONS;
import static com.github.sarxos.ha.deployment.HaDotNames.PERSISTENT;
import static com.github.sarxos.ha.deployment.HaDotNames.REDUCER;
import static com.github.sarxos.ha.deployment.HaDotNames.SENSORS;
import static com.github.sarxos.ha.deployment.HaDotNames.TRANSIENT;
import static com.github.sarxos.ha.deployment.HaDotNames.WHEN;
import static com.github.sarxos.ha.deployment.utils.IndexUtils.findFieldsWith;
import static com.github.sarxos.ha.deployment.utils.IndexUtils.findMethodsWith;
import static com.github.sarxos.ha.deployment.utils.IndexUtils.findTypesWith;
import static com.github.sarxos.ha.deployment.utils.StreamUtils.concat;
import static java.util.stream.Collectors.toSet;

import java.lang.reflect.Modifier;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import org.jboss.jandex.ClassInfo;
import org.jboss.jandex.DotName;
import org.jboss.jandex.FieldInfo;
import org.jboss.jandex.IndexView;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Persistent;
import com.github.sarxos.ha.api.Reducer;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.api.Transient;
import com.github.sarxos.ha.deployment.errors.InvalidPersistenceException;
import com.github.sarxos.ha.deployment.errors.ModelException;
import com.github.sarxos.ha.deployment.utils.AnnotationTargetUtils;


/**
 * Checks the declarations that decide whether a value survives a restart: {@link Transient},
 * {@link Persistent} and the Java keyword {@code transient} on entity fields.
 * <p>
 * An entity that a human sets, a {@link Switch} or a {@link Numeric}, comes back after a restart,
 * and so does a state of a {@link Reducer}. Only such a field, or the record of such a state, can
 * have one of the annotations. Methods cannot have them at all, the {@code @Target} of the
 * annotations stops that at compile time. So a computed entity and a sensor method never get here.
 */
final class PersistenceRules {

	private PersistenceRules() {
		// Utility.
	}

	/**
	 * Checks all fields and types of the application with {@link Transient} or {@link Persistent},
	 * and all entity fields with the keyword {@code transient}. A field in a mixin that two devices
	 * share gives one error, because the rules read the index and not the entities of each device.
	 *
	 * @param index the index of the application
	 * @return Problems found, empty when the declarations are valid
	 */
	static List<ModelException> check(final IndexView index) {

		final var fieldErrors = checkFields(index);
		final var keywordErrors = checkTransientKeywords(index);
		final var typeErrors = checkTypes(index);

		return concat(fieldErrors, keywordErrors, typeErrors).toList();
	}

	/**
	 * Checks all fields with {@link Transient} or {@link Persistent}.
	 *
	 * @param index the index of the application
	 * @return One problem per wrong field
	 */
	private static Stream<ModelException> checkFields(final IndexView index) {
		return findFieldsWith(index, PERSISTENCE_ANNOTATIONS)
			.map(PersistenceRules::checkField)
			.flatMap(Optional::stream);
	}

	/**
	 * Checks that no entity field has the Java keyword {@code transient}.
	 *
	 * @param index the index of the application
	 * @return One problem per field with the keyword
	 */
	private static Stream<ModelException> checkTransientKeywords(final IndexView index) {
		return findFieldsWith(index, ENTITY_ANNOTATIONS)
			.filter(PersistenceRules::isTransientKeywordPresent)
			.map(InvalidPersistenceException::keyword);
	}

	/**
	 * Checks all types with {@link Transient} or {@link Persistent}.
	 *
	 * @param index the index of the application
	 * @return One problem per wrong type
	 */
	private static Stream<ModelException> checkTypes(final IndexView index) {

		final var reducerStates = findReducerStates(index);

		return findTypesWith(index, PERSISTENCE_ANNOTATIONS)
			.map(type -> checkType(type, reducerStates))
			.flatMap(Optional::stream);
	}

	/**
	 * Finds the states of all reducers of the application.
	 *
	 * @param index the index of the application
	 * @return Names of the states that can have instances
	 */
	private static Set<DotName> findReducerStates(final IndexView index) {
		return findMethodsWith(index, List.of(REDUCER))
			.map(AnnotationTargetUtils::getMethodReturnType)
			.map(stateType -> ReducerStateScanner.scan(index, stateType))
			.flatMap(List::stream)
			.map(ClassInfo::name)
			.collect(toSet());
	}

	/**
	 * Checks one type with {@link Transient} or {@link Persistent}.
	 *
	 * @param type the annotated type
	 * @param reducerStates names of the states of all reducers
	 * @return Error, empty when the declaration is valid
	 */
	private static Optional<ModelException> checkType(final ClassInfo type, final Set<DotName> reducerStates) {

		final var name = type.name();
		final var isTransient = type.hasDeclaredAnnotation(TRANSIENT);
		final var isPersistent = type.hasDeclaredAnnotation(PERSISTENT);
		final var annotation = isTransient ? "Transient" : "Persistent";

		// The two annotations say the opposite, so the framework cannot know which one is meant.

		if (isTransient && isPersistent) {
			return Optional.of(InvalidPersistenceException.bothOnState(name));
		}

		// The framework reads the annotation only on the states. On another type, for example on
		// the sealed type itself, it would be ignored silently.

		final var isReducerState = reducerStates.contains(name);

		if (!isReducerState) {
			return Optional.of(InvalidPersistenceException.notState(name, annotation));
		}

		return Optional.empty();
	}

	/**
	 * Checks one field with {@link Transient} or {@link Persistent}. A field gets at most one
	 * error, because each later rule makes sense only when the earlier ones pass.
	 *
	 * @param field the field
	 * @return Error, empty when the declaration is valid
	 */
	private static Optional<ModelException> checkField(final FieldInfo field) {

		final var isTransient = field.hasDeclaredAnnotation(TRANSIENT);
		final var isPersistent = field.hasDeclaredAnnotation(PERSISTENT);
		final var annotation = isTransient ? "Transient" : "Persistent";

		// The two annotations say the opposite, so the framework cannot know which one is meant.

		if (isTransient && isPersistent) {
			return Optional.of(InvalidPersistenceException.both(field));
		}

		// Without an entity annotation the framework would ignore the annotation silently.

		if (!isEntity(field)) {
			return Optional.of(InvalidPersistenceException.notEntity(field, annotation));
		}

		// The value of a @When entity is a projection of the reducer state. If it came back from
		// the broker as a plain value, it would skip the trial of the command on the reducer.

		if (field.hasDeclaredAnnotation(WHEN)) {
			return Optional.of(InvalidPersistenceException.when(field, annotation));
		}

		// A sampling entity reads its source again right after the start, so the annotation would
		// promise something that never happens.

		if (SensorPolicies.isSampling(field)) {
			return Optional.of(InvalidPersistenceException.sampling(field, annotation));
		}

		// A sensor field gets its value from the device code, not from a human, so it does not
		// come back after a restart either.

		final var readOnlyKind = readOnlyKind(field);

		if (readOnlyKind.isPresent()) {
			return Optional.of(InvalidPersistenceException.readOnly(field, annotation, readOnlyKind.get()));
		}

		return Optional.empty();
	}

	/**
	 * Returns the simple name of the entity annotation of a read-only entity field, which is
	 * {@link Sensor} or {@link BinarySensor}. A switch or a number has none.
	 *
	 * @param field the entity field
	 * @return Simple name of the annotation, empty for a field that is not read-only
	 */
	private static Optional<String> readOnlyKind(final FieldInfo field) {
		return SENSORS
			.stream()
			.filter(field::hasDeclaredAnnotation)
			.map(DotName::withoutPackagePrefix)
			.findFirst();
	}

	/**
	 * Checks whether the field has the Java keyword {@code transient}. The framework does not read
	 * the keyword, so the build rejects it, and {@link Transient} stays the only way to say it.
	 *
	 * @param field the entity field
	 * @return True when the field is {@code transient}
	 */
	private static boolean isTransientKeywordPresent(final FieldInfo field) {

		final var flags = field.flags();
		final var isTransient = Modifier.isTransient(flags);

		return isTransient;
	}
}
