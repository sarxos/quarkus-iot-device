package com.github.sarxos.ha.deployment;

import org.jboss.jandex.DotName;
import org.jboss.jandex.IndexView;
import org.jboss.jandex.MethodInfo;

import io.quarkus.arc.deployment.InvokerFactoryBuildItem;
import io.quarkus.arc.deployment.RegisteredComponentsBuildItem;
import io.quarkus.arc.processor.BeanInfo;
import io.quarkus.arc.processor.InvokerInfo;


/**
 * Creates invokers of sensor methods with the ArC Invoker API. ArC generates the invoker class at
 * build time, so the runtime calls the method without reflection. The invoker looks up the device
 * bean itself. Sampling sensors and computed sensors use the same invokers.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class SensorInvokers {

	private SensorInvokers() {
		// Code all over the place, not in the constructor though, dummy!
	}

	/**
	 * Creates the invoker of a sensor method.
	 *
	 * @param factory the factory of invokers
	 * @param beans all beans found by ArC
	 * @param beanIndex the index ArC works with
	 * @param entity the sensor entity declared by a method without parameters
	 * @return Invoker of the sensor method
	 */
	static InvokerInfo create(
		final InvokerFactoryBuildItem factory,
		final RegisteredComponentsBuildItem beans,
		final IndexView beanIndex,
		final EntityBuildItem entity) {

		final var device = entity.device();
		final var deviceTYpe = device.type();
		final var deviceClass = deviceTYpe.name();
		final var bean = bean(beans, deviceClass);
		final var method = resolve(beanIndex, entity.method());

		return factory
			.createInvoker(bean, method)
			.withInstanceLookup()
			.build();
	}

	/**
	 * Finds the bean of a device class. Every device class is a bean, because the extension adds a
	 * scope to device classes without one. A bean stream can be used once, so every lookup takes a
	 * new one.
	 */
	private static BeanInfo bean(final RegisteredComponentsBuildItem beans, final DotName deviceClass) {
		return beans
			.beanStream()
			.classBeans()
			.withBeanClass(deviceClass)
			.firstResult()
			.orElseThrow(() -> new IllegalStateException("Device " + deviceClass + " is not a bean"));
	}

	/**
	 * Finds the same method in the index ArC works with. ArC checks that the method belongs to the
	 * bean by looking it up in the methods of the bean class and its supertypes. Jandex compares
	 * the declaring classes of two methods by identity, and two index views can give different
	 * objects for the same class, so the method must come from the index of ArC.
	 *
	 * @param beanIndex the index ArC works with
	 * @param method the sensor method from the combined index, without parameters
	 * @return The same method from the index of ArC
	 */
	private static MethodInfo resolve(final IndexView beanIndex, final MethodInfo method) {

		final var owner = method
			.declaringClass()
			.name();
		final var name = method.name();

		return beanIndex
			.getClassByName(owner)
			.method(name);
	}
}
