package com.github.sarxos.ha.runtime;

import java.util.ArrayList;

import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.runtime.SamplingEntities.SamplingEntity;

import io.quarkus.arc.BeanCreator;
import io.quarkus.arc.SyntheticCreationalContext;


/**
 * Creates the {@link SamplingEntities} synthetic bean from its parameters. The extension sets six
 * parameters of the same length. Index {@code i} of each array describes one sampling entity.
 *
 * @author Bartosz Firyn (sarxos)
 */
public class SamplingEntitiesCreator implements BeanCreator<SamplingEntities> {

	/**
	 * Parameter with the device identifiers, {@code String[]}.
	 */
	public static final String DEVICE_IDS = "deviceIds";

	/**
	 * Parameter with the entity identifiers, {@code String[]}.
	 */
	public static final String ENTITY_IDS = "entityIds";

	/**
	 * Parameter with the names of the device bean classes, {@code String[]}.
	 */
	public static final String DEVICE_CLASSES = "deviceClasses";

	/**
	 * Parameter with the names of the classes that declare the fields, {@code String[]}.
	 */
	public static final String DECLARING_CLASSES = "declaringClasses";

	/**
	 * Parameter with the field names, {@code String[]}.
	 */
	public static final String FIELD_NAMES = "fieldNames";

	/**
	 * Parameter with the names of the source bean types, {@code String[]}.
	 */
	public static final String SOURCE_CLASSES = "sourceClasses";

	@Override
	public SamplingEntities create(final SyntheticCreationalContext<SamplingEntities> context) {

		final var params = context.getParams();
		final var deviceIds = (String[]) params.get(DEVICE_IDS);
		final var entityIds = (String[]) params.get(ENTITY_IDS);
		final var deviceClasses = (String[]) params.get(DEVICE_CLASSES);
		final var declaringClasses = (String[]) params.get(DECLARING_CLASSES);
		final var fieldNames = (String[]) params.get(FIELD_NAMES);
		final var sourceClasses = (String[]) params.get(SOURCE_CLASSES);
		final var entities = new ArrayList<SamplingEntity>();

		for (var i = 0; i < deviceIds.length; i++) {
			final var address = new EntityAddress(deviceIds[i], entityIds[i]);
			final var entity = new SamplingEntity(
				address,
				deviceClasses[i],
				declaringClasses[i],
				fieldNames[i],
				sourceClasses[i]);
			entities.add(entity);
		}

		return new SamplingEntities(entities);
	}
}
