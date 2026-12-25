package com.github.sarxos.ha.runtime;

import java.util.ArrayList;

import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.runtime.DeviceMethods.DeviceMethod;

import io.quarkus.arc.BeanCreator;
import io.quarkus.arc.SyntheticCreationalContext;
import jakarta.enterprise.invoke.Invoker;


/**
 * Creates the {@link DeviceMethods} synthetic bean from its parameters. The extension sets three
 * parameters of the same length. Index {@code i} of each array describes one method.
 *
 * @author Bartosz Firyn (sarxos)
 */
public class DeviceMethodsCreator implements BeanCreator<DeviceMethods> {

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
	public DeviceMethods create(final SyntheticCreationalContext<DeviceMethods> context) {

		final var params = context.getParams();
		final var deviceIds = (String[]) params.get(DEVICE_IDS);
		final var entityIds = (String[]) params.get(ENTITY_IDS);
		final var invokers = (Invoker<Object, Object>[]) params.get(INVOKERS);
		final var methods = new ArrayList<DeviceMethod>();

		for (var i = 0; i < invokers.length; i++) {
			final var address = new EntityAddress(deviceIds[i], entityIds[i]);
			final var method = new DeviceMethod(address, invokers[i]);
			methods.add(method);
		}

		return new DeviceMethods(methods);
	}
}
