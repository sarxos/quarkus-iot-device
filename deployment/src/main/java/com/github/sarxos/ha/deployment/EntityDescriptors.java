package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.HaDotNames.OBJECT;
import static com.github.sarxos.ha.deployment.HaDotNames.TRANSIENT;
import static com.github.sarxos.ha.deployment.utils.EntityItemUtils.isReducer;
import static org.jboss.jandex.Type.Kind.CLASS;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jboss.jandex.DotName;
import org.jboss.jandex.IndexView;
import org.jboss.jandex.Type;

import com.github.sarxos.ha.api.Reducer.When;
import com.github.sarxos.ha.api.Transient;
import com.github.sarxos.ha.runtime.DeviceDescriptor;
import com.github.sarxos.ha.runtime.DeviceModel;
import com.github.sarxos.ha.runtime.EntityDescriptor;


/**
 * Creates runtime descriptors of entities from build items. The runtime gets them through a static
 * init service that creates {@link DeviceModel}, so it never reads annotations.
 * <p>
 * This runs before the validation steps, because ArC needs synthetic beans before it validates.
 * So it must not fail on an invalid model. It creates a descriptor anyway, and the validation
 * steps report the problem.
 */
final class EntityDescriptors {

	private EntityDescriptors() {
		// Utility class with static methods only, never instantiated.
	}

	/**
	 * Creates descriptors of all entities. All entities of one device share one device descriptor.
	 *
	 * @param index the index holding the annotation classes
	 * @param entities the entities of all devices
	 * @return One descriptor per entity, in the order of the entities
	 */
	static List<EntityDescriptor> of(final IndexView index, final List<EntityBuildItem> entities) {

		// Device descriptors already created, by device build item.

		final var devices = new HashMap<DeviceClassBuildItem, DeviceDescriptor>();

		return entities
			.stream()
			.map(entity -> describe(index, entity, devices))
			.toList();
	}

	private static EntityDescriptor describe(
		final IndexView index,
		final EntityBuildItem entity,
		final Map<DeviceClassBuildItem, DeviceDescriptor> devices) {

		final var deviceItem = entity.device();
		final var device = devices.computeIfAbsent(deviceItem, item -> describe(index, item));
		final var annotation = entity.annotation();
		final var attributes = EntityAttributes.of(annotation, index);
		final var kind = entity.kind();
		final var builder = EntityDescriptor
			.builder()
			.device(device)
			.id(entity.id())
			.name(attributes.name())
			.kind(kind)
			.valueType(valueType(entity));

		switch (kind) {
			case SENSOR -> sensor(builder, attributes);
			case BINARY_SENSOR -> binarySensor(builder, attributes);
			case SWITCH -> switchEntity(builder, attributes);
			case NUMERIC -> numeric(builder, attributes);
			case REDUCER -> reducer(builder, entity);
		}

		if (entity.hasWhen()) {
			builder.when(load(entity.when()));
		}

		builder.persistent(isPersistent(entity));

		// A reducer has no policy of a sensor method. The reducer rules report @Sampling or
		// @Computing on it, and the descriptor must not make the reducer a sensor method.

		if (!isReducer(entity)) {
			policy(builder, entity);
		}

		return builder.build();
	}

	/**
	 * Checks whether the entity gets back its value from before a restart. An entity that a human
	 * sets, a switch or a number, comes back by default, unless it has {@link Transient}, or
	 * {@link When}, which makes its value a projection of the reducer state. The state of a
	 * reducer comes back when at least one of its states has no {@link Transient}. A wrong use of
	 * the annotations is reported by {@link PersistenceRules}.
	 *
	 * @param entity the entity
	 * @return True for a persistent switch or number, and for a reducer with a persistent state
	 */
	private static boolean isPersistent(final EntityBuildItem entity) {

		if (isReducer(entity)) {
			return entity
				.states()
				.stream()
				.anyMatch(Reductions::isPersistentState);
		}

		final var isSetByHuman = entity
			.kind()
			.writable();

		if (!isSetByHuman) {
			return false;
		}

		final var hasWhen = entity.hasWhen();

		if (hasWhen) {
			return false;
		}

		final var isField = entity.isFieldEntity();

		// Only a field can have @Transient, so an entity declared otherwise keeps the default.

		if (!isField) {
			return true;
		}

		final var isTransient = entity
			.field()
			.hasDeclaredAnnotation(TRANSIENT);

		return !isTransient;
	}

	private static DeviceDescriptor describe(final IndexView index, final DeviceClassBuildItem device) {

		final var annotation = device.annotation();
		final var attributes = DeviceAttributes.of(annotation, index);
		final var id = device.id();
		final var name = attributes.name();
		final var manufacturer = attributes.manufacturer();
		final var model = attributes.model();
		final var type = device.type();
		final var beanClass = load(type.name());

		return new DeviceDescriptor(id, name, manufacturer, model, beanClass);
	}

	private static void sensor(final EntityDescriptor.Builder builder, final EntityAttributes attributes) {
		builder
			.unit(attributes.unit())
			.deviceClass(attributes.sensorDeviceClass())
			.stateClass(attributes.stateClass())
			.icon(attributes.icon());
	}

	/**
	 * Describes the policy of a read-only entity. A field or method with {@code @Sampling} gets
	 * its period, and a method with {@code @Computing} is a computed sensor. A wrong period, a
	 * missing policy or both policies are left out here, the validation steps report them.
	 *
	 * @param builder the descriptor being built
	 * @param entity the entity
	 */
	private static void policy(final EntityDescriptor.Builder builder, final EntityBuildItem entity) {

		final var target = entity.target();
		final var computed = SensorPolicies.isComputing(target);

		SensorPolicies
			.period(target)
			.ifPresent(builder::every);

		builder.computed(computed);
	}

	private static void binarySensor(final EntityDescriptor.Builder builder, final EntityAttributes attributes) {
		builder
			.deviceClass(attributes.binarySensorDeviceClass())
			.icon(attributes.icon());
	}

	/**
	 * Describes a switch. The name has a suffix, because {@code switch} is a Java keyword.
	 *
	 * @param builder the descriptor being built
	 * @param attributes the attributes of the entity annotation
	 */
	private static void switchEntity(final EntityDescriptor.Builder builder, final EntityAttributes attributes) {
		builder
			.deviceClass(attributes.switchDeviceClass())
			.icon(attributes.icon());
	}

	private static void numeric(final EntityDescriptor.Builder builder, final EntityAttributes attributes) {
		builder
			.unit(attributes.unit())
			.deviceClass(attributes.numericDeviceClass())
			.range(attributes.min(), attributes.max())
			.step(attributes.step())
			.mode(attributes.mode())
			.initial(attributes.initial())
			.icon(attributes.icon());
	}

	/**
	 * Describes a reducer. The runtime computes its next state from the reduction, which holds the
	 * initial state, the arguments of the method and all states.
	 *
	 * @param builder the descriptor being built
	 * @param entity the entity
	 */
	private static void reducer(final EntityDescriptor.Builder builder, final EntityBuildItem entity) {

		final var reduction = Reductions.of(entity);

		builder.reduction(reduction);
	}

	/**
	 * Returns the value type of an entity, for example {@link Double} for {@code State<Double>},
	 * or {@link Long} for a method that returns {@code long}. An entity without a class value
	 * type, for example a method that returns {@code void}, gets {@link Object}. The validation
	 * steps report such an entity and stop the build.
	 */
	private static Class<?> valueType(final EntityBuildItem entity) {
		return load(valueTypeName(entity));
	}

	/**
	 * Returns the name of the value type of an entity, the same type as in its descriptor. The
	 * extension generates the event type of each such value type, see
	 * {@link ChangeLiteralGenerator}.
	 *
	 * @param entity the entity
	 * @return The name of the value type, {@link Object} for an entity without a class value type
	 */
	static DotName valueTypeName(final EntityBuildItem entity) {
		return EntityTypes
			.valueOf(entity)
			.filter(EntityDescriptors::isClass)
			.map(Type::name)
			.orElse(OBJECT);
	}

	private static boolean isClass(final Type type) {
		return type.kind() == CLASS;
	}

	/**
	 * Loads a class of the application at build time. Quarkus writes the class as a constant into
	 * the generated startup bytecode, so the runtime gets it without a lookup by name.
	 *
	 * @param name the name of the class
	 * @return The class
	 */
	static Class<?> load(final DotName name) {

		final var loader = Thread
			.currentThread()
			.getContextClassLoader();
		final var className = name.toString();

		try {
			return Class.forName(className, false, loader);
		} catch (final ClassNotFoundException e) {
			throw new IllegalStateException("Class " + className + " is in the index, but cannot be loaded.", e);
		}
	}
}
