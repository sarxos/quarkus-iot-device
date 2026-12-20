package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.HaDotNames.ENTITY_ANNOTATIONS;
import static com.github.sarxos.ha.deployment.utils.IdUtils.isValidId;
import static java.util.stream.Collectors.toSet;
import static org.apache.commons.lang3.StringUtils.isNotBlank;
import static org.jboss.jandex.AnnotationTarget.Kind.FIELD;
import static org.jboss.jandex.AnnotationTarget.Kind.METHOD;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.AnnotationTarget;
import org.jboss.jandex.ClassInfo;
import org.jboss.jandex.DotName;
import org.jboss.jandex.IndexView;

import com.github.sarxos.ha.deployment.errors.DeviceMissingException;
import com.github.sarxos.ha.deployment.errors.InvalidDeviceIdException;
import com.github.sarxos.ha.deployment.errors.ModelException;


/**
 * Checks devices - every entity field and every entity method belongs to a device, and every
 * device has an identifier that fits into MQTT topics and Home Assistant entity identifiers.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class DeviceRules {

	/**
	 * Attribute of {@code @HaDevice} with the declared device identifier.
	 */
	private static final String ID = "id";

	private DeviceRules() {
		// Utility.
	}

	/**
	 * Checks that every device identifier is made of lower case letters, digits and single
	 * underscores. The identifier becomes part of MQTT topics and of entity identifiers in Home
	 * Assistant, which keeps only these characters. The rule covers also the identifier made from
	 * the class name, because a class name can have letters such as {@code ż}.
	 *
	 * @param devices the device classes
	 * @return One error per device with an invalid identifier
	 */
	static List<ModelException> ids(final List<DeviceClassBuildItem> devices) {
		return devices
			.stream()
			.filter(DeviceRules::hasInvalidId)
			.map(DeviceRules::invalidId)
			.toList();
	}

	/**
	 * Tells whether the device identifier does not fit into topics and entity identifiers.
	 *
	 * @param device the device class
	 * @return True when the identifier is invalid
	 */
	private static boolean hasInvalidId(final DeviceClassBuildItem device) {

		final var id = device.id();
		final var valid = isValidId(id);

		return !valid;
	}

	/**
	 * Makes the error for a device with an invalid identifier.
	 *
	 * @param device the device class
	 * @return Error that names the device and suggests a valid identifier
	 */
	private static ModelException invalidId(final DeviceClassBuildItem device) {

		final var type = device.type();
		final var id = device.id();
		final var declared = isDeclaredId(device);

		return new InvalidDeviceIdException(type, id, declared);
	}

	/**
	 * Tells whether the device identifier is set in {@code @HaDevice(id)}, or made from the class
	 * name.
	 *
	 * @param device the device class
	 * @return True when {@code @HaDevice(id)} is set
	 */
	private static boolean isDeclaredId(final DeviceClassBuildItem device) {

		final var value = device
			.annotation()
			.value(ID);

		if (value == null) {
			return false;
		}

		final var declared = value.asString();

		return isNotBlank(declared);
	}

	/**
	 * Finds orphans. An orphan is an entity field or an entity method in a class that is not a
	 * device class and not a superclass of a device class. No device has the member, so it never
	 * becomes an entity.
	 * <p>
	 * Methods of interfaces are not checked. An interface is a mixin. A mixin method becomes an
	 * entity of each device that implements the interface. A library can offer a mixin that no
	 * device of the application implements, and this is not an error.
	 *
	 * @param index the index of the application
	 * @param entities the entities owned by devices
	 * @return Problems found, empty when every entity member belongs to a device
	 */
	static List<ModelException> check(final IndexView index, final List<EntityBuildItem> entities) {

		// Names of device classes and of all their superclasses. An entity member must be declared
		// in one of them. We compare names and not ClassInfo objects. Jandex compares ClassInfo by
		// identity, and two index views can give different objects for the same class.

		final var deviceClasses = entities
			.stream()
			.map(EntityBuildItem::device)
			.distinct()
			.flatMap(device -> classHierarchy(index, device.type()))
			.collect(toSet());

		return ENTITY_ANNOTATIONS
			.stream()
			.map(index::getAnnotations)
			.flatMap(Collection::stream)
			.map(AnnotationInstance::target)
			.filter(DeviceRules::isEntityMember)
			.filter(DeviceRules::isNotMixinMethod)
			.filter(member -> isOrphan(member, deviceClasses))
			.<ModelException> map(DeviceMissingException::new)
			.toList();
	}

	/**
	 * Mister, who are my parents?
	 */
	private static Stream<DotName> classHierarchy(final IndexView index, final ClassInfo type) {

		final var names = new ArrayList<DotName>();

		var current = type;

		while (current != null) {
			names.add(current.name());
			current = index.getClassByName(current.superName());
		}

		return names.stream();
	}

	/**
	 * Tells whether an entity annotation is on an entity member - a field or an entity method.
	 * Annotations on parameters are qualifiers of injection points and observers. Producer methods
	 * and synthetic methods carry the annotations, but they are not entities.
	 */
	private static boolean isEntityMember(final AnnotationTarget target) {
		return switch (target.kind()) {
			case FIELD -> true;
			case METHOD -> EntityScanner.isEntityCandidate(target.asMethod());
			default -> false;
		};
	}

	/**
	 * Tells whether a member is not a method of an interface. See {@link #check} for why mixin
	 * methods are not checked.
	 */
	private static boolean isNotMixinMethod(final AnnotationTarget member) {

		final var method = member.kind() == METHOD;

		if (!method) {
			return true;
		}

		final var mixin = member
			.asMethod()
			.declaringClass()
			.isInterface();

		return !mixin;
	}

	/**
	 * Tells whether an entity member is an orphan - no device has it. This happens when:
	 * <ul>
	 * <li>the class of the member has no {@code @HaDevice}, for example the annotation is
	 * forgotten,</li>
	 * <li>the member is in a class that only uses a device, for example a controller declares
	 * {@code @Sensor State<Double>} next to an {@code @Inject} of the device.</li>
	 * </ul>
	 *
	 * @param member the entity field or the entity method
	 * @param deviceClasses names of device classes and of their superclasses
	 * @return True when no device has the member
	 */
	private static boolean isOrphan(final AnnotationTarget member, final Set<DotName> deviceClasses) {

		final var declaringClass = declaringClass(member);
		final var inDevice = deviceClasses.contains(declaringClass);

		return !inDevice;
	}

	/**
	 * Returns the name of the class that declares the member. The member is a field or a method,
	 * because {@link #isEntityMember} lets only these through.
	 */
	private static DotName declaringClass(final AnnotationTarget member) {

		final var field = member.kind() == FIELD;

		if (field) {
			return member
				.asField()
				.declaringClass()
				.name();
		}

		return member
			.asMethod()
			.declaringClass()
			.name();
	}
}
