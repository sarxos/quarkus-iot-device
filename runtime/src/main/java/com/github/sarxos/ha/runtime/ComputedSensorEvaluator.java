package com.github.sarxos.ha.runtime;

import static com.github.sarxos.ha.runtime.SensorSampler.REGISTRATION_PRIORITY;
import static org.apache.commons.lang3.exception.ExceptionUtils.throwableOfType;

import com.github.sarxos.ha.api.StateUnavailableException;
import com.github.sarxos.ha.api.TimeService;
import com.github.sarxos.ha.runtime.DeviceMethods.DeviceMethod;
import com.github.sarxos.ha.runtime.ReadTracker.Tracked;
import com.github.sarxos.ha.runtime.ReadTracker.Tracked.Failure;
import com.github.sarxos.ha.runtime.ReadTracker.Tracked.Success;

import io.quarkus.logging.Log;
import io.quarkus.runtime.StartupEvent;
import jakarta.annotation.Priority;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.invoke.Invoker;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Evaluates computed sensors - sensor methods with {@code @Computing}. The value of a computed sensor
 * comes from other entities of the device.
 * <p>
 * A computed sensor has no injection point, so nothing creates its state when the device is
 * created. This bean creates and registers the states at startup, together with the sampling
 * sensors, before the registry starts the devices and before the transports announce the entities.
 * The registry computes the sensors for the first time when their device has read its sampling
 * sensors, so a computed sensor finds the values it needs.
 * <p>
 * The registry decides when a sensor is computed again - after a change of an entity the sensor
 * read in its last computation. This bean only evaluates the method and records what it reads.
 */
@Singleton
public class ComputedSensorEvaluator {

	/**
	 * State of one computed sensor with what is needed to calculate it.
	 *
	 * @param state the registered state
	 * @param invoker calls the sensor method
	 */
	private record RegisteredSensor(EntityState<Object> state, Invoker<Object, Object> invoker) {}

	@Inject
	DeviceMethods methods;

	@Inject
	DeviceModel model;

	@Inject
	DeviceRegistry registry;

	@Inject
	ChangeBus bus;

	@Inject
	TimeService time;

	@Inject
	SensorMethodCalls calls;

	/**
	 * Creates and registers the states of all computed sensors in one transaction. The registry
	 * computes them when their device starts.
	 *
	 * @param event the startup event
	 */
	void register(@Observes @Priority(REGISTRATION_PRIORITY) final StartupEvent event) {

		final var computed = methods.matching(model, EntityDescriptor::isComputed);

		registry.transaction(() -> computed.forEach(this::register));
	}

	/**
	 * Creates and registers the state of one computed sensor, and gives the registry the way to
	 * compute it.
	 *
	 * @param method the computed sensor method with its invoker
	 */
	private void register(final DeviceMethod method) {

		final var address = method.address();
		final var descriptor = model.entity(address);
		final var state = new EntityState<Object>(descriptor, null, registry, bus, time);
		final var invoker = method.invoker();
		final var registered = new RegisteredSensor(state, invoker);

		registry.register(state);
		calls.register(state);
		registry.compute(state, () -> evaluate(registered));
	}

	/**
	 * Calls one computed sensor method and records what it reads. Only the call is tracked. The
	 * registry sets the result later, after it links the dependencies, so the reads of the
	 * observers of the new value are not dependencies of the sensor. A failed call is logged and
	 * keeps the last value, so one broken sensor does not stop the others. The registry warns about
	 * a slow call.
	 *
	 * @param sensor the registered computed sensor
	 * @return The value or the exception of the call, with the entities the method read
	 */
	private Tracked<Object> evaluate(final RegisteredSensor sensor) {

		final var state = sensor.state();
		final var invoker = sensor.invoker();

		final var address = state.address();
		final var tracked = ReadTracker.track(() -> SensorMethodCalls.evaluate(address, invoker));

		switch (tracked) {
			case Success<Object> success -> warnWhenNoReads(state, success);
			case Failure<Object> failure -> reportFailure(state, failure);
		}

		return tracked;
	}

	/**
	 * Warns when a computed sensor read no entity. Nothing can make such a sensor dirty, so it
	 * never changes. The warning comes only once for each sensor, because a sensor without
	 * dependencies is computed only once, at registration.
	 *
	 * @param state the state of the computed sensor
	 * @param success the result of the computation
	 */
	private static void warnWhenNoReads(
		final EntityState<Object> state,
		final Success<Object> success) {

		final var reads = success.reads();

		if (!reads.isEmpty()) {
			return;
		}

		final var message = """
			Computed sensor %s read no entity, so its value %s never changes. \
			Read a State field in the sensor method, or add every to the sensor \
			to call the method periodically.""".formatted(state.address(), success.value());

		Log.warn(message);
	}

	/**
	 * Reports that a computed sensor method failed. The sensor keeps its last value. A sensor that
	 * read an entity without a value has not failed, it only waits, so it gives no warning. The
	 * sensor will be computed again when that entity gets a value.
	 *
	 * @param state the state of the computed sensor
	 * @param failure the result of the computation
	 */
	private static void reportFailure(final EntityState<Object> state, final Failure<Object> failure) {

		final var error = failure.error();
		final var unavailable = throwableOfType(error, StateUnavailableException.class);

		if (unavailable != null) {
			Log.debugf("Computed sensor %s waits for a value. %s", state.address(), unavailable.getMessage());
			return;
		}

		Log.warnf(error, """
			Computed sensor %s failed, the value stays %s. The sensor will be computed \
			again when an entity it read changes.""", state.address(), state.get());
	}
}
