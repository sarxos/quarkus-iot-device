package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.HaDotNames.ENTITY_ANNOTATIONS;
import static com.github.sarxos.ha.deployment.HaDotNames.PERSISTENCE_ANNOTATIONS;
import static com.github.sarxos.ha.deployment.HaDotNames.PERSISTENT;
import static com.github.sarxos.ha.deployment.HaDotNames.SENSORS;
import static com.github.sarxos.ha.deployment.HaDotNames.TRANSIENT;
import static com.github.sarxos.ha.deployment.HaDotNames.WHEN;
import static java.util.stream.Collectors.toCollection;
import static org.jboss.jandex.AnnotationTarget.Kind.FIELD;

import java.lang.reflect.Modifier;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.AnnotationTarget;
import org.jboss.jandex.DotName;
import org.jboss.jandex.FieldInfo;
import org.jboss.jandex.IndexView;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Persistent;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.api.Transient;
import com.github.sarxos.ha.deployment.errors.InvalidPersistenceException;
import com.github.sarxos.ha.deployment.errors.ModelException;


/**
 * Checks the declarations that decide whether a value survives a restart: {@link Transient},
 * {@link Persistent} and the Java keyword {@code transient} on entity fields.
 * <p>
 * Only an entity that a human sets, a {@link Switch} or a {@link Numeric}, comes back after a
 * restart, so only such an entity can have one of the annotations. Methods cannot have them at
 * all, the {@code @Target} of the annotations stops that at compile time. So a computed entity
 * and a sensor method never get here.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class PersistenceRules {

	private PersistenceRules() {
		// Utility.
	}

	/**
	 * Checks all fields of the application with {@link Transient} or {@link Persistent}, and
	 * all entity fields with the keyword {@code transient}. A field in a mixin that two devices
	 * share gives one error, because the rules read the index and not the entities of each device.
	 *
	 * @param index the index of the application
	 * @return Problems found, empty when the declarations are valid
	 */
	static List<ModelException> check(final IndexView index) {

		// First the fields with @Transient or @Persistent, then the entity fields with the Java
		// keyword transient. Each wrong field gives one error, and the errors fail the build.

		final var persistenceAnnotatedFields = fieldsWith(index, PERSISTENCE_ANNOTATIONS);
		final var transientDeclaredFields = fieldsWith(index, ENTITY_ANNOTATIONS)
			.stream()
			.filter(PersistenceRules::isTransientKeyword)
			.toList();

		final var annotationErrors = persistenceAnnotatedFields
			.stream()
			.map(PersistenceRules::check)
			.flatMap(Optional::stream);
		final var keywordErrors = transientDeclaredFields
			.stream()
			.<ModelException> map(InvalidPersistenceException::keyword);

		return Stream
			.concat(annotationErrors, keywordErrors)
			.toList();
	}

	/**
	 * Finds the fields with any of the annotations, each field once, in the order of the
	 * annotations.
	 *
	 * @param index the index of the application
	 * @param annotations names of the annotations
	 * @return The fields, without methods, types and parameters
	 */
	private static Set<FieldInfo> fieldsWith(final IndexView index, final List<DotName> annotations) {
		return annotations
			.stream()
			.flatMap(annotation -> index
				.getAnnotations(annotation)
				.stream())
			.map(AnnotationInstance::target)
			.filter(PersistenceRules::isField)
			.map(AnnotationTarget::asField)
			.collect(toCollection(LinkedHashSet::new));
	}

	/**
	 * Checks one field with {@link Transient} or {@link Persistent}. A field gets at most one
	 * error, because each later rule makes sense only when the earlier ones pass.
	 *
	 * @param field the field
	 * @return Error, empty when the declaration is valid
	 */
	private static Optional<ModelException> check(final FieldInfo field) {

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
	 * Checks whether the annotation stands on a field.
	 *
	 * @param target the annotated member
	 * @return True for a field, false for a type, a method or a parameter
	 */
	private static boolean isField(final AnnotationTarget target) {
		return target.kind() == FIELD;
	}

	/**
	 * Checks whether the field declares an entity.
	 *
	 * @param field the field
	 * @return True when the field has an entity annotation
	 */
	private static boolean isEntity(final FieldInfo field) {
		return ENTITY_ANNOTATIONS
			.stream()
			.anyMatch(field::hasDeclaredAnnotation);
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
	private static boolean isTransientKeyword(final FieldInfo field) {

		final var flags = field.flags();
		final var isTransient = Modifier.isTransient(flags);

		return isTransient;
	}
}
