package com.github.sarxos.ha.deployment;

import static java.util.stream.Collectors.groupingBy;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.AnnotationTransformation;
import org.jboss.jandex.AnnotationTransformation.TransformationContext;
import org.jboss.jandex.ClassInfo;
import org.jboss.jandex.DotName;

import com.github.sarxos.ha.runtime.SensorMethodBinding;
import com.github.sarxos.ha.runtime.SensorMethodInterceptor;


/**
 * Adds {@link SensorMethodBinding} to each device class with sensor methods, so that
 * {@link SensorMethodInterceptor} intercepts the calls of the sensor methods.
 * <p>
 * The binding is on the class, not on the methods. ArC ignores method-level bindings of the default
 * methods of interfaces, and a sensor method of a mixin is such a method. A class-level binding
 * reaches them, and also the overrides of sensor methods in the device class. Private and static
 * methods are never intercepted, and {@link EntityRules} reports private sensor methods.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class SensorMethodTransformation {

	private static final DotName BINDING = DotName.createSimple(SensorMethodBinding.class);

	private SensorMethodTransformation() {
		// Binds things, never gets bound.
	}

	/**
	 * Creates the transformation.
	 *
	 * @param sampling the sampling sensor methods of all devices
	 * @param computed the computed sensor methods of all devices
	 * @return Transformation for ArC
	 */
	static AnnotationTransformation create(
		final List<SamplingSensorBuildItem> sampling,
		final List<ComputedSensorBuildItem> computed) {

		final var samplingEntities = sampling
			.stream()
			.map(SamplingSensorBuildItem::entity);

		final var computedEntities = computed
			.stream()
			.map(ComputedSensorBuildItem::entity);

		final Map<DotName, List<EntityBuildItem>> byDevice = Stream
			.concat(samplingEntities, computedEntities)
			.collect(groupingBy(SensorMethodTransformation::deviceName));

		return AnnotationTransformation
			.forClasses()
			.whenClass(clazz -> hasSensorMethods(clazz, byDevice))
			.transform(context -> addBinding(context, byDevice));
	}

	/**
	 * Tells whether the class is a device with sensor methods.
	 *
	 * @param clazz the class seen by ArC
	 * @param byDevice the sensor methods by name of the device class
	 * @return True for a device class with sensor methods
	 */
	private static boolean hasSensorMethods(
		final ClassInfo clazz,
		final Map<DotName, List<EntityBuildItem>> byDevice) {

		final var name = clazz.name();

		return byDevice.containsKey(name);
	}

	/**
	 * Adds the binding with the sensor methods of the device. The arrays of method names and
	 * entity ids have the same order, so the interceptor finds the entity at the index of the
	 * method.
	 *
	 * @param context the transformation of the device class
	 * @param byDevice the sensor methods by name of the device class
	 */
	private static void addBinding(
		final TransformationContext context,
		final Map<DotName, List<EntityBuildItem>> byDevice) {

		final var clazz = (ClassInfo) context.declaration();
		final var name = clazz.name();
		final var entities = byDevice.get(name);
		final var device = entities
			.getFirst()
			.device()
			.id();

		final var methods = entities
			.stream()
			.map(SensorMethodTransformation::methodName)
			.toArray(String[]::new);

		final var ids = entities
			.stream()
			.map(EntityBuildItem::id)
			.toArray(String[]::new);

		final var binding = AnnotationInstance
			.builder(BINDING)
			.add("device", device)
			.add("methods", methods)
			.add("entities", ids)
			.build();

		context.add(binding);
	}

	/**
	 * Returns the name of the sensor method of the entity.
	 *
	 * @param entity the entity declared by a method
	 * @return Name of the method
	 */
	private static String methodName(final EntityBuildItem entity) {
		return entity
			.method()
			.name();
	}

	/**
	 * Returns the name of the device class that owns the entity.
	 *
	 * @param entity the entity
	 * @return Name of the device class
	 */
	private static DotName deviceName(final EntityBuildItem entity) {
		return entity
			.device()
			.type()
			.name();
	}
}
