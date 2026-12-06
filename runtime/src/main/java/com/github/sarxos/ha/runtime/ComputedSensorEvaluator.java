package com.github.sarxos.ha.runtime;

import static com.github.sarxos.ha.runtime.SensorSampler.REGISTRATION_PRIORITY;

import java.util.List;

import com.github.sarxos.ha.api.TimeService;
import com.github.sarxos.ha.runtime.ComputedSensors.ComputedSensor;

import io.quarkus.logging.Log;
import io.quarkus.runtime.StartupEvent;
import jakarta.annotation.Priority;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.invoke.Invoker;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Evaluates computed sensors - sensor methods without a period. The value of a computed sensor
 * comes from other entities of the device.
 * <p>
 * A computed sensor has no injection point, so nothing creates its state when the device is
 * created. This bean creates and registers the states at startup, together with the sampling
 * sensors, before the registry validates the devices and before the transports announce the
 * entities. Then it calculates each computed sensor once, so Home Assistant gets a value at once.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
public class ComputedSensorEvaluator {

	/**
	 * Arguments of a sensor method, which has no parameters.
	 */
	private static final Object[] NO_ARGUMENTS = {};

	@Inject
	ComputedSensors sensors;

	@Inject
	DeviceModel model;

	@Inject
	DeviceRegistry registry;

	@Inject
	ChangeBus bus;

	@Inject
	TimeService time;

	/**
	 * States of the computed sensors. Set once at startup.
	 */
	private volatile List<RegisteredSensor> registered = List.of();

	/**
	 * Creates and registers the states of all computed sensors, then calculates them once under
	 * the registry lock.
	 *
	 * @param event the startup event
	 */
	void register(@Observes @Priority(REGISTRATION_PRIORITY) final StartupEvent event) {

		registered = sensors
			.sensors()
			.stream()
			.map(this::register)
			.toList();

		registry.atomically(this::computeAll);
	}

	private RegisteredSensor register(final ComputedSensor sensor) {

		final var address = sensor.address();
		final var descriptor = model.entity(address);
		final var state = new EntityState<Object>(descriptor, null, registry, bus, time);
		final var invoker = sensor.invoker();

		registry.register(state);

		return new RegisteredSensor(state, invoker);
	}

	private void computeAll() {
		registered.forEach(ComputedSensorEvaluator::compute);
	}

	/**
	 * Calls one computed sensor method and sets its result. A failed call keeps the last value, so
	 * one broken sensor does not stop the others.
	 */
	private static void compute(final RegisteredSensor sensor) {

		final var state = sensor.state();
		final var invoker = sensor.invoker();
		final Object value;

		try {
			value = invoker.invoke(null, NO_ARGUMENTS);
		} catch (final Exception e) {
			Log.warnf(e, "Computed sensor %s failed, the value stays %s", state.address(), state.get());
			return;
		}

		state.set(value);
	}

	/**
	 * State of one computed sensor with what is needed to calculate it.
	 *
	 * @param state the registered state
	 * @param invoker calls the sensor method
	 */
	private record RegisteredSensor(EntityState<Object> state, Invoker<Object, Object> invoker) {}
}
