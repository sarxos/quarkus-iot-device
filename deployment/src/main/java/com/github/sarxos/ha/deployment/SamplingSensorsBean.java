package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.runtime.SamplingSensorsCreator.DEVICE_IDS;
import static com.github.sarxos.ha.runtime.SamplingSensorsCreator.ENTITY_IDS;
import static com.github.sarxos.ha.runtime.SamplingSensorsCreator.INVOKERS;

import java.util.List;

import org.jboss.jandex.IndexView;

import com.github.sarxos.ha.runtime.SamplingSensors;
import com.github.sarxos.ha.runtime.SamplingSensorsCreator;

import io.quarkus.arc.deployment.InvokerFactoryBuildItem;
import io.quarkus.arc.deployment.RegisteredComponentsBuildItem;
import io.quarkus.arc.deployment.SyntheticBeanBuildItem;
import io.quarkus.arc.processor.InvokerInfo;
import jakarta.inject.Singleton;


/**
 * Declares the {@link SamplingSensors} synthetic bean. For every sensor method it creates an invoker
 * with {@link SensorInvokers}, so the runtime calls the method without reflection.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class SamplingSensorsBean {

	private SamplingSensorsBean() {
		// Makes a bean, but never becomes one.
	}

	/**
	 * Creates the synthetic bean with one invoker per sensor method. The bean exists also without
	 * any sensor method, so the runtime can always inject it.
	 * <p>
	 * The bean is forced to be an application class. Its generated class creates the invokers, and
	 * ArC generates them next to the device classes, which belong to the application. In dev mode
	 * and tests only the runtime class loader sees application classes, so the bean must be
	 * defined there too.
	 *
	 * @param factory the factory of invokers
	 * @param beans all beans found by ArC
	 * @param beanIndex the index ArC works with
	 * @param sensors the sensor methods the framework can call
	 * @return Synthetic bean of the sensor methods
	 */
	static SyntheticBeanBuildItem create(
		final InvokerFactoryBuildItem factory,
		final RegisteredComponentsBuildItem beans,
		final IndexView beanIndex,
		final List<SamplingSensorBuildItem> sensors) {

		final var count = sensors.size();
		final var deviceIds = new String[count];
		final var entityIds = new String[count];
		final var invokers = new InvokerInfo[count];

		for (var i = 0; i < count; i++) {

			final var sensor = sensors.get(i);
			final var entity = sensor.entity();
			final var device = entity.device();

			deviceIds[i] = device.id();
			entityIds[i] = entity.id();
			invokers[i] = SensorInvokers.create(factory, beans, beanIndex, entity);
		}

		return SyntheticBeanBuildItem
			.configure(SamplingSensors.class)
			.scope(Singleton.class)
			.creator(SamplingSensorsCreator.class)
			.param(DEVICE_IDS, deviceIds)
			.param(ENTITY_IDS, entityIds)
			.param(INVOKERS, invokers)
			.forceApplicationClass()
			.unremovable()
			.done();
	}
}
