package com.github.sarxos.ha.runtime;

import static com.github.sarxos.ha.runtime.DeviceRegistry.VALIDATION_PRIORITY;

import java.time.Duration;
import java.util.List;

import com.github.sarxos.ha.api.TimeService;
import com.github.sarxos.ha.api.Tick;
import com.github.sarxos.ha.runtime.DeviceMethods.DeviceMethod;

import io.quarkus.logging.Log;
import io.quarkus.runtime.StartupEvent;
import jakarta.annotation.Priority;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.invoke.Invoker;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Calls sensor methods on ticks and publishes their results. Each method is called on the first
 * tick after start, and then every period declared in {@code @Sampling(every = ...)}.
 * <p>
 * A sensor method has no injection point, so nothing creates its state when the device is
 * created. This bean creates and registers the states at startup, before the registry validates
 * the devices and before the transports announce the entities.
 */
@Singleton
public class SensorSampler {

	/**
	 * Startup priority of the registration. Eager devices register their fields earlier,
	 * validation runs later.
	 */
	public static final int REGISTRATION_PRIORITY = VALIDATION_PRIORITY - 100;

	/**
	 * Startup priority of the registration of everything that is sampled, the sampling sensor
	 * methods and the sampling entities, just before the computed sensors. A computed sensor that
	 * reads a sampled value at start then finds its entity. The read is a dependency, so the
	 * computed sensor is computed again after the first sample.
	 */
	static final int SAMPLING_REGISTRATION_PRIORITY = REGISTRATION_PRIORITY - 1;

	/**
	 * The device methods with their invokers, created at build time.
	 */
	@Inject
	DeviceMethods methods;

	/**
	 * The model with the descriptors of all entities.
	 */
	@Inject
	DeviceModel model;

	/**
	 * The registry, where the states of the sensor methods are registered.
	 */
	@Inject
	DeviceRegistry registry;

	/**
	 * The bus that sends the changes of the states.
	 */
	@Inject
	ChangeBus bus;

	/**
	 * The time of the changes.
	 */
	@Inject
	TimeService time;

	@Inject
	SensorMethodCalls calls;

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
	void register(@Observes @Priority(SAMPLING_REGISTRATION_PRIORITY) final StartupEvent event) {
		registered = methods
			.matching(model, EntityDescriptor::isSampling)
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

	/**
	 * Creates the state of one sensor method and registers it.
	 *
	 * @param method the sensor method with its invoker
	 * @return The registered state with what is needed to refresh it
	 */
	private RegisteredSensor register(final DeviceMethod method) {

		final var address = method.address();
		final var descriptor = model.entity(address);
		final var state = new EntityState<Object>(descriptor, null, registry, bus, time);
		final var every = descriptor.every();
		final var invoker = method.invoker();
		final var registered = new RegisteredSensor(state, every, invoker);

		state.resampleWith(() -> sample(registered));
		registry.register(state);
		calls.register(state);

		return registered;
	}

	/**
	 * Checks whether a sensor method is due. The first tick after start calls all methods, so Home
	 * Assistant gets the values without waiting a full period.
	 *
	 * @param sensor the sensor method
	 * @param tick the tick
	 * @return True when the sensor method must be called on this tick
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
	 *
	 * @param sensor the sensor method
	 */
	private static void sample(final RegisteredSensor sensor) {

		final var state = sensor.state();
		final var address = state.address();
		final var invoker = sensor.invoker();
		final Object value;

		// A call of a sensor method inside the body returns a value and never calls the body
		// again. A helper method that calls itself without end still overflows the stack. The
		// error is caught like an exception, so it does not stop the other sensors of the tick.

		try {
			value = SensorMethodCalls.evaluate(address, invoker);
		} catch (final Exception | StackOverflowError e) {
			Log.warnf(e, "Sensor method of %s failed, the value stays %s", address, state.get());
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
	private record RegisteredSensor(
		EntityState<Object> state,
		Duration every,
		Invoker<Object, Object> invoker) {}
}
