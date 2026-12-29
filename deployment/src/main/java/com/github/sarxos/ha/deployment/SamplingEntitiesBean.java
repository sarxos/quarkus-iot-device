package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.runtime.SamplingEntitiesCreator.DECLARING_CLASSES;
import static com.github.sarxos.ha.runtime.SamplingEntitiesCreator.DEVICE_CLASSES;
import static com.github.sarxos.ha.runtime.SamplingEntitiesCreator.DEVICE_IDS;
import static com.github.sarxos.ha.runtime.SamplingEntitiesCreator.ENTITY_IDS;
import static com.github.sarxos.ha.runtime.SamplingEntitiesCreator.FIELD_NAMES;
import static com.github.sarxos.ha.runtime.SamplingEntitiesCreator.SOURCE_CLASSES;

import java.util.List;

import com.github.sarxos.ha.runtime.SamplingEntities;
import com.github.sarxos.ha.runtime.SamplingEntitiesCreator;

import io.quarkus.arc.deployment.SyntheticBeanBuildItem;
import jakarta.inject.Singleton;


/**
 * Creates the {@link SamplingEntities} synthetic bean, with class and field names as parameters.
 */
final class SamplingEntitiesBean {

	private SamplingEntitiesBean() {
		// Makes a bean, but never becomes one.
	}

	/**
	 * Creates the synthetic bean. It counts as an application class, because its parameters come
	 * from the devices of the application. Otherwise ArC would keep the bean over a live reload, and
	 * the application would still have the old list of sampling entities.
	 *
	 * @param sampling the sampling entities
	 * @return Synthetic bean of the sampling entities
	 */
	static SyntheticBeanBuildItem create(final List<SamplingEntityBuildItem> sampling) {

		final var count = sampling.size();
		final var deviceIds = new String[count];
		final var entityIds = new String[count];
		final var deviceClasses = new String[count];
		final var declaringClasses = new String[count];
		final var fieldNames = new String[count];
		final var sourceClasses = new String[count];

		for (var i = 0; i < count; i++) {

			final var sampled = sampling.get(i);
			final var entity = sampled.entity();
			final var device = entity.device();
			final var field = sampled.field();

			deviceIds[i] = device.id();
			entityIds[i] = entity.id();
			deviceClasses[i] = device
				.type()
				.name()
				.toString();
			declaringClasses[i] = field.declaringClass().name().toString();
			fieldNames[i] = field.name();
			sourceClasses[i] = sampled.source().toString();
		}

		return SyntheticBeanBuildItem
			.configure(SamplingEntities.class)
			.scope(Singleton.class)
			.creator(SamplingEntitiesCreator.class)
			.param(DEVICE_IDS, deviceIds)
			.param(ENTITY_IDS, entityIds)
			.param(DEVICE_CLASSES, deviceClasses)
			.param(DECLARING_CLASSES, declaringClasses)
			.param(FIELD_NAMES, fieldNames)
			.param(SOURCE_CLASSES, sourceClasses)
			.forceApplicationClass()
			.unremovable()
			.done();
	}
}
