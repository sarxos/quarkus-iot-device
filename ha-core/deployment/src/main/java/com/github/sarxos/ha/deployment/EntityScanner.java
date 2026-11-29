package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.HaDotNames.ENTITY_ANNOTATIONS;
import static com.github.sarxos.ha.deployment.HaDotNames.ENTITY_KINDS;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.ClassInfo;
import org.jboss.jandex.FieldInfo;
import org.jboss.jandex.IndexView;

import com.github.sarxos.ha.runtime.Names;


/**
 * Finds the entity fields of devices.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class EntityScanner {

	private EntityScanner() {
		// Utility class.
	}

	/**
	 * Finds the entities of all devices. A device owns the entity fields declared in its class and
	 * in all its superclasses.
	 *
	 * @param index the index of the application
	 * @param devices the devices found in the index
	 * @return One build item per entity of every device
	 */
	static List<EntityBuildItem> scan(final IndexView index, final List<DeviceClassBuildItem> devices) {
		return devices
			.stream()
			.flatMap(device -> entitiesOf(index, device))
			.toList();
	}

	/**
	 * Tells which entity annotation, if any, a field has.
	 *
	 * @param field the field
	 * @return The entity annotation, empty when the field is not an entity
	 */
	static Optional<AnnotationInstance> entityAnnotation(final FieldInfo field) {
		return ENTITY_ANNOTATIONS
			.stream()
			.map(field::declaredAnnotation)
			.filter(Objects::nonNull)
			.findFirst();
	}

	private static Stream<EntityBuildItem> entitiesOf(final IndexView index, final DeviceClassBuildItem device) {
		return hierarchy(index, device.type())
			.stream()
			.map(ClassInfo::fields)
			.flatMap(List::stream)
			.map(field -> entity(device, field))
			.flatMap(Optional::stream);
	}

	private static List<ClassInfo> hierarchy(final IndexView index, final ClassInfo type) {

		final var classes = new ArrayList<ClassInfo>();

		var current = type;

		while (current != null) {
			classes.add(current);
			current = index.getClassByName(current.superName());
		}

		return classes;
	}

	private static Optional<EntityBuildItem> entity(final DeviceClassBuildItem device, final FieldInfo field) {
		return entityAnnotation(field).map(annotation -> entity(device, field, annotation));
	}

	private static EntityBuildItem entity(
		final DeviceClassBuildItem device,
		final FieldInfo field,
		final AnnotationInstance annotation) {

		final var id = Names.snake(field.name());
		final var kind = ENTITY_KINDS.get(annotation.name());

		return new EntityBuildItem(device, id, kind, field, annotation);
	}
}
