package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.HaDotNames.ENTITY_ANNOTATIONS;
import static java.util.stream.Collectors.toSet;
import static org.jboss.jandex.AnnotationTarget.Kind.FIELD;

import java.util.Collection;
import java.util.List;
import java.util.Set;

import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.FieldInfo;
import org.jboss.jandex.IndexView;

import com.github.sarxos.ha.deployment.errors.DeviceMissingException;
import com.github.sarxos.ha.deployment.errors.ModelException;


/**
 * Checks that every entity field belongs to a device.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class DeviceRules {

	private DeviceRules() {
		// Utility.
	}

	/**
	 * Finds entity fields that no device owns - fields outside device classes and their
	 * superclasses.
	 *
	 * @param index the index of the application
	 * @param entities the entities owned by devices
	 * @return Problems found, empty when every entity field belongs to a device
	 */
	static List<ModelException> check(final IndexView index, final List<EntityBuildItem> entities) {

		// Keys of all entity fields that some device owns. A field in a superclass is owned when
		// at least one device extends that superclass.

		final var owned = entities
			.stream()
			.map(EntityBuildItem::field)
			.map(DeviceRules::key)
			.collect(toSet());

		return ENTITY_ANNOTATIONS
			.stream()
			.map(index::getAnnotations)
			.flatMap(Collection::stream)
			.filter(DeviceRules::isOnField)
			.map(DeviceRules::field)
			.filter(field -> isOrphan(field, owned))
			.<ModelException> map(DeviceMissingException::new)
			.toList();
	}

	private static boolean isOnField(final AnnotationInstance annotation) {
		return annotation
			.target()
			.kind() == FIELD;
	}

	private static FieldInfo field(final AnnotationInstance annotation) {
		return annotation
			.target()
			.asField();
	}

	private static boolean isOrphan(final FieldInfo field, final Set<String> owned) {

		final var key = key(field);
		final var known = owned.contains(key);

		return !known;
	}

	/**
	 * Makes a text key for a field, for example {@code com.example.Lamp#lamp}. The key is the name
	 * of the declaring class and the field name, so it is the same for every copy of the field.
	 * <p>
	 * We compare keys and not {@link FieldInfo} objects, because Jandex compares the declaring
	 * classes of two fields by identity. Two index views can give different objects for the same
	 * field, and then the objects are not equal.
	 *
	 * @param field the field
	 * @return Key unique in the application
	 */
	private static String key(final FieldInfo field) {

		final var owner = field
			.declaringClass()
			.name();

		return owner + "#" + field.name();
	}
}
