package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.HaDotNames.ENTITY_ANNOTATIONS;
import static com.github.sarxos.ha.deployment.HaDotNames.ENTITY_KINDS;
import static com.github.sarxos.ha.deployment.HaDotNames.PRODUCES;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.AnnotationTarget;
import org.jboss.jandex.ClassInfo;
import org.jboss.jandex.FieldInfo;
import org.jboss.jandex.IndexView;
import org.jboss.jandex.MethodInfo;

import com.github.sarxos.ha.runtime.Names;


/**
 * Finds the entities of devices - entity fields, and entity methods with mixins.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class EntityScanner {

	private EntityScanner() {
		// Utility class.
	}

	/**
	 * Finds the entities of all devices. A device owns:
	 * <ul>
	 * <li>the entity fields declared in its class and in all its superclasses,</li>
	 * <li>the entity methods declared in its class, in all its superclasses and in all interfaces
	 * these classes implement.</li>
	 * </ul>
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
	 * Tells which entity annotation, if any, a field or a method has.
	 *
	 * @param target the field or method
	 * @return The entity annotation, empty when the target is not an entity
	 */
	static Optional<AnnotationInstance> entityAnnotation(final AnnotationTarget target) {
		return ENTITY_ANNOTATIONS
			.stream()
			.map(target::declaredAnnotation)
			.filter(Objects::nonNull)
			.findFirst();
	}

	/**
	 * Tells whether a method can be an entity. Producer methods carry entity annotations as
	 * qualifiers, and the compiler adds synthetic bridge methods with copies of annotations.
	 * Neither of them is an entity.
	 *
	 * @param method the method
	 * @return True when an entity annotation on the method declares an entity
	 */
	static boolean isEntityCandidate(final MethodInfo method) {

		final var producer = method.hasDeclaredAnnotation(PRODUCES);

		if (producer) {
			return false;
		}

		final var synthetic = method.isSynthetic();

		return !synthetic;
	}

	private static Stream<EntityBuildItem> entitiesOf(final IndexView index, final DeviceClassBuildItem device) {

		final var hierarchy = DeviceHierarchy.of(index, device.type());
		final var classes = hierarchy.classes();
		final var interfaces = hierarchy.interfaces();
		final var fields = fields(classes);
		final var methods = methods(classes, interfaces);

		return Stream
			.<AnnotationTarget> concat(fields, methods)
			.map(target -> entity(device, target))
			.flatMap(Optional::stream);
	}

	private static Stream<FieldInfo> fields(final List<ClassInfo> classes) {
		return classes
			.stream()
			.map(ClassInfo::fields)
			.flatMap(List::stream);
	}

	/**
	 * Returns candidate entity methods of classes and interfaces. A method overridden in a
	 * subclass, or in a class that implements the interface, comes only once - from the most
	 * specific type, which is the first one in the hierarchy.
	 */
	private static Stream<MethodInfo> methods(final List<ClassInfo> classes, final List<ClassInfo> interfaces) {

		// Signatures of methods already taken, for example "uptime()".

		final var taken = new HashSet<String>();

		return Stream
			.concat(classes.stream(), interfaces.stream())
			.map(ClassInfo::methods)
			.flatMap(List::stream)
			.filter(EntityScanner::isEntityCandidate)
			.filter(method -> entityAnnotation(method).isPresent())
			.filter(method -> taken.add(signature(method)));
	}

	private static String signature(final MethodInfo method) {

		final var parameters = method
			.parameterTypes()
			.toString();

		return method.name() + parameters;
	}

	private static Optional<EntityBuildItem> entity(final DeviceClassBuildItem device, final AnnotationTarget target) {
		return entityAnnotation(target).map(annotation -> entity(device, target, annotation));
	}

	private static EntityBuildItem entity(
		final DeviceClassBuildItem device,
		final AnnotationTarget target,
		final AnnotationInstance annotation) {

		final var name = memberName(target);
		final var id = Names.snake(name);
		final var kind = ENTITY_KINDS.get(annotation.name());

		return new EntityBuildItem(device, id, kind, target, annotation);
	}

	private static String memberName(final AnnotationTarget target) {
		return switch (target.kind()) {
			case FIELD -> fieldName(target);
			case METHOD -> methodName(target);
			default -> throw new IllegalArgumentException("Entity must be a field or a method: " + target);
		};
	}

	private static String fieldName(final AnnotationTarget target) {
		return target
			.asField()
			.name();
	}

	private static String methodName(final AnnotationTarget target) {
		return target
			.asMethod()
			.name();
	}
}
