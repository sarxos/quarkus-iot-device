package com.github.sarxos.ha.testkit;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;

import com.github.sarxos.ha.runtime.DeviceRegistry;
import com.github.sarxos.ha.runtime.HaConfig;
import com.github.sarxos.ha.runtime.ReducerEvaluator;
import com.github.sarxos.ha.runtime.Ticker;

import jakarta.enterprise.context.Dependent;
import jakarta.enterprise.inject.Produces;
import jakarta.enterprise.inject.spi.InjectionPoint;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Creates {@link DeviceProbe} instances for the device given as the type argument.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
public class DeviceProbeProducer {

	@Inject
	DeviceRegistry registry;

	@Inject
	TestTimeService time;

	@Inject
	Ticker ticker;

	@Inject
	HaConfig config;

	@Inject
	ReducerEvaluator reducers;

	/**
	 * Creates a probe of the device declared as the type argument of the injection point.
	 *
	 * @param <D> type of the device bean
	 * @param ip the injection point, {@code DeviceProbe<YourDevice>}
	 * @return New probe
	 */
	@Produces
	@Dependent
	<D> DeviceProbe<D> probe(final InjectionPoint ip) {

		final var deviceClass = deviceClass(ip.getType());
		final var device = registry
			.devices()
			.stream()
			.filter(candidate -> candidate.beanClass() == deviceClass)
			.findFirst()
			.orElseThrow(() -> new IllegalStateException(deviceClass.getName()
				+ " is not a registered @HaDevice. Is it annotated with @Startup?"));

		return new DeviceProbe<>(device, registry, reducers, time, ticker, config);
	}

	private static Class<?> deviceClass(final Type type) {

		if (type instanceof ParameterizedType parameterized
			&& parameterized.getActualTypeArguments()[0] instanceof Class<?> deviceClass) {
			return deviceClass;
		}

		throw new IllegalArgumentException("Declare the probe as DeviceProbe<YourDevice>, not " + type);
	}
}
