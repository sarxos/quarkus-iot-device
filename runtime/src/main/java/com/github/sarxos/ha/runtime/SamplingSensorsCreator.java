package com.github.sarxos.ha.runtime;

import java.util.ArrayList;

import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.runtime.SamplingSensors.SamplingSensor;

import io.quarkus.arc.BeanCreator;
import io.quarkus.arc.SyntheticCreationalContext;
import jakarta.enterprise.invoke.Invoker;


/**
 * Creates the {@link SamplingSensors} synthetic bean from its parameters. The extension sets three
 * parameters of the same length. Index {@code i} of each array describes one sensor method.
 *
 * @author Bartosz Firyn (sarxos)
 */
public class SamplingSensorsCreator implements BeanCreator<SamplingSensors> {

	/**
	 * Parameter with the device identifiers, {@code String[]}.
	 */
	public static final String DEVICE_IDS = "deviceIds";

	/**
	 * Parameter with the entity identifiers, {@code String[]}.
	 */
	public static final String ENTITY_IDS = "entityIds";

	/**
	 * Parameter with the invokers of the methods, {@code Invoker[]}.
	 */
	public static final String INVOKERS = "invokers";

	@Override
	@SuppressWarnings("unchecked")
	public SamplingSensors create(final SyntheticCreationalContext<SamplingSensors> context) {

		final var params = context.getParams();
		final var deviceIds = (String[]) params.get(DEVICE_IDS);
		final var entityIds = (String[]) params.get(ENTITY_IDS);
		final var invokers = (Invoker<Object, Object>[]) params.get(INVOKERS);
		final var sensors = new ArrayList<SamplingSensor>();

		for (var i = 0; i < invokers.length; i++) {

			final var address = new EntityAddress(deviceIds[i], entityIds[i]);
			final var sensor = new SamplingSensor(address, invokers[i]);

			sensors.add(sensor);
		}

		return new SamplingSensors(sensors);
	}
}
