package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.runtime.ComputedSensorsCreator.DEVICE_IDS;
import static com.github.sarxos.ha.runtime.ComputedSensorsCreator.ENTITY_IDS;
import static com.github.sarxos.ha.runtime.ComputedSensorsCreator.INVOKERS;

import java.util.List;

import org.jboss.jandex.IndexView;

import com.github.sarxos.ha.runtime.ComputedSensors;
import com.github.sarxos.ha.runtime.ComputedSensorsCreator;

import io.quarkus.arc.deployment.InvokerFactoryBuildItem;
import io.quarkus.arc.deployment.RegisteredComponentsBuildItem;
import io.quarkus.arc.deployment.SyntheticBeanBuildItem;
import io.quarkus.arc.processor.InvokerInfo;
import jakarta.inject.Singleton;


/**
 * Declares the {@link ComputedSensors} synthetic bean. For every computed sensor it creates an
 * invoker with {@link SensorInvokers}, so the runtime calls the method without reflection.
 *
 * @author Bartosz Firyn (sarxos)
 */
final class ComputedSensorsBean {

	private ComputedSensorsBean() {
		// Twin of SamplingSensorsBean, also never instantiated.
	}

	/**
	 * Creates the synthetic bean with one invoker per computed sensor. The bean exists also without
	 * any computed sensor, so the runtime can always inject it.
	 * <p>
	 * The bean is forced to be an application class, for the same reason as
	 * {@link SamplingSensorsBean}. ArC generates the invokers next to the device classes, which
	 * belong to the application.
	 *
	 * @param factory the factory of invokers
	 * @param beans all beans found by ArC
	 * @param beanIndex the index ArC works with
	 * @param sensors the computed sensors
	 * @return Synthetic bean of the computed sensors
	 */
	static SyntheticBeanBuildItem create(
		final InvokerFactoryBuildItem factory,
		final RegisteredComponentsBuildItem beans,
		final IndexView beanIndex,
		final List<ComputedSensorBuildItem> sensors) {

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
			.configure(ComputedSensors.class)
			.scope(Singleton.class)
			.creator(ComputedSensorsCreator.class)
			.param(DEVICE_IDS, deviceIds)
			.param(ENTITY_IDS, entityIds)
			.param(INVOKERS, invokers)
			.forceApplicationClass()
			.unremovable()
			.done();
	}
}
