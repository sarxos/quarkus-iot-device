package com.github.sarxos.ha.runtime;

import static com.github.sarxos.ha.runtime.DeviceRegistry.VALIDATION_PRIORITY;

import java.time.Duration;
import java.util.List;

import com.github.sarxos.ha.api.TimeService;
import com.github.sarxos.ha.api.Tick;
import com.github.sarxos.ha.runtime.SamplingSensors.SamplingSensor;

import io.quarkus.logging.Log;
import io.quarkus.runtime.StartupEvent;
import jakarta.annotation.Priority;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.invoke.Invoker;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Calls sensor methods on ticks and publishes their results. Each method is called on the first
 * tick after start, and then every period declared in {@code @Sensor(every = ...)}.
 * <p>
 * A sensor method has no injection point, so nothing creates its state when the device is
 * created. This bean creates and registers the states at startup, before the registry validates
 * the devices and before the transports announce the entities.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
public class SensorSampler {

	/**
	 * Startup priority of the registration. Eager devices register their fields earlier,
	 * validation runs later.
	 */
	public static final int REGISTRATION_PRIORITY = VALIDATION_PRIORITY - 100;

	/**
	 * Arguments of a sensor method, which has no parameters.
	 */
	private static final Object[] NO_ARGUMENTS = {};

	@Inject
	SamplingSensors sensors;

	@Inject
	DeviceModel model;

	@Inject
	DeviceRegistry registry;

	@Inject
	ChangeBus bus;

	@Inject
	TimeService time;

	/**
	 * States of the sensor methods. Set once at startup, read on every tick.
	 */
	private volatile List<RegisteredSensor> registered = List.of();

	/**
	 * Creates and registers the states of all sensor methods. They have no value until the first
	 * tick.
	 *
	 * @param event the startup event
	 */
	void register(@Observes @Priority(REGISTRATION_PRIORITY) final StartupEvent event) {
		registered = sensors
			.sensors()
			.stream()
			.map(this::register)
			.toList();
	}

	/**
	 * Calls the sensor methods due on this tick. Ticks fire under the registry lock, so a call
	 * never interleaves with a command.
	 *
	 * @param tick the tick
	 */
	void sample(@Observes final Tick tick) {
		registered
			.stream()
			.filter(sensor -> isDue(sensor, tick))
			.forEach(SensorSampler::sample);
	}

	private RegisteredSensor register(final SamplingSensor sensor) {

		final var address = sensor.address();
		final var descriptor = model.entity(address);
		final var state = new EntityState<Object>(descriptor, null, registry, bus, time);
		final var every = descriptor.every();
		final var invoker = sensor.invoker();

		registry.register(state);

		return new RegisteredSensor(state, every, invoker);
	}

	/**
	 * Tells whether a sensor method is due. The first tick after start calls all methods, so Home
	 * Assistant gets the values without waiting a full period.
	 */
	private static boolean isDue(final RegisteredSensor sensor, final Tick tick) {

		final var first = tick.sequence() == 1;

		if (first) {
			return true;
		}

		return tick.every(sensor.every());
	}

	/**
	 * Calls one sensor method and sets its result. A failed call keeps the last value, so one
	 * broken sensor does not stop the others.
	 */
	private static void sample(final RegisteredSensor sensor) {

		final var state = sensor.state();
		final var invoker = sensor.invoker();
		final Object value;

		try {
			value = invoker.invoke(null, NO_ARGUMENTS);
		} catch (final Exception e) {
			Log.warnf(e, "Sensor method of %s failed, the value stays %s", state.address(), state.get());
			return;
		}

		state.set(value);
	}

	/**
	 * State of one sensor method with what is needed to refresh it.
	 *
	 * @param state the registered state
	 * @param every period between calls
	 * @param invoker calls the sensor method
	 */
	private record RegisteredSensor(EntityState<Object> state, Duration every, Invoker<Object, Object> invoker) {}
}
