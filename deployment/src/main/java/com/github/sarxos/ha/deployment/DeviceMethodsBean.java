package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.runtime.DeviceMethodsCreator.DEVICE_IDS;
import static com.github.sarxos.ha.runtime.DeviceMethodsCreator.ENTITY_IDS;
import static com.github.sarxos.ha.runtime.DeviceMethodsCreator.INVOKERS;

import java.util.List;

import org.jboss.jandex.IndexView;

import com.github.sarxos.ha.runtime.DeviceMethods;
import com.github.sarxos.ha.runtime.DeviceMethodsCreator;

import io.quarkus.arc.deployment.InvokerFactoryBuildItem;
import io.quarkus.arc.deployment.RegisteredComponentsBuildItem;
import io.quarkus.arc.deployment.SyntheticBeanBuildItem;
import io.quarkus.arc.processor.InvokerInfo;
import jakarta.inject.Singleton;


/**
 * Declares the {@link DeviceMethods} synthetic bean. For every device method the framework calls
 * (sampling sensors, computed sensors, reducers) it creates an invoker with
 * {@link DeviceMethodInvokers}, so the runtime calls the method without reflection.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class DeviceMethodsBean {

	private DeviceMethodsBean() {
		// One factory method, nothing to keep.
	}

	/**
	 * Creates the synthetic bean with one invoker per method. The bean exists also without any
	 * method, so the runtime can always inject it.
	 * <p>
	 * The bean is forced to be an application class. Its generated class creates the invokers, and
	 * ArC generates them next to the device classes, which belong to the application. In dev mode
	 * and tests only the runtime class loader sees application classes, so the bean must be
	 * defined there too.
	 *
	 * @param factory the factory of invokers
	 * @param beans all beans found by ArC
	 * @param beanIndex the index ArC works with
	 * @param methods the entity methods the framework can call
	 * @return Synthetic bean of the device methods
	 */
	static SyntheticBeanBuildItem create(
		final InvokerFactoryBuildItem factory,
		final RegisteredComponentsBuildItem beans,
		final IndexView beanIndex,
		final List<EntityBuildItem> methods) {

		final var count = methods.size();
		final var deviceIds = new String[count];
		final var entityIds = new String[count];
		final var invokers = new InvokerInfo[count];

		for (var i = 0; i < count; i++) {
			final var entity = methods.get(i);
			deviceIds[i] = entity
				.device()
				.id();
			entityIds[i] = entity.id();
			invokers[i] = DeviceMethodInvokers.create(factory, beans, beanIndex, entity);
		}

		return SyntheticBeanBuildItem
			.configure(DeviceMethods.class)
			.scope(Singleton.class)
			.creator(DeviceMethodsCreator.class)
			.param(DEVICE_IDS, deviceIds)
			.param(ENTITY_IDS, entityIds)
			.param(INVOKERS, invokers)
			.forceApplicationClass()
			.unremovable()
			.done();
	}
}
