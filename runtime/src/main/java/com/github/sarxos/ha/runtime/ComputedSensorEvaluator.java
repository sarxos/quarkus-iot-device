package com.github.sarxos.ha.runtime;

import static com.github.sarxos.ha.runtime.SensorSampler.REGISTRATION_PRIORITY;

import com.github.sarxos.ha.api.TimeService;
import com.github.sarxos.ha.runtime.ComputedSensors.ComputedSensor;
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
 * Evaluates computed sensors - sensor methods without a period. The value of a computed sensor
 * comes from other entities of the device.
 * <p>
 * A computed sensor has no injection point, so nothing creates its state when the device is
 * created. This bean creates and registers the states at startup, together with the sampling
 * sensors, before the registry validates the devices and before the transports announce the
 * entities. All sensors are computed at the end of the registration, so Home Assistant gets a
 * value at once.
 * <p>
 * The registry decides when a sensor is computed again - after a change of an entity the sensor
 * read in its last computation. This bean only evaluates the method and records what it reads.
 *
 * @author Bartosz Firyn (sarxos)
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
	 * Creates and registers the states of all computed sensors in one transaction. The registry
	 * computes them when the transaction ends.
	 *
	 * @param event the startup event
	 */
	void register(@Observes @Priority(REGISTRATION_PRIORITY) final StartupEvent event) {

		final var computed = sensors.sensors();

		registry.transaction(() -> computed.forEach(this::register));
	}

	/**
	 * Creates and registers the state of one computed sensor, and gives the registry the way to
	 * compute it.
	 *
	 * @param sensor the computed sensor with its invoker
	 */
	private void register(final ComputedSensor sensor) {

		final var address = sensor.address();
		final var descriptor = model.entity(address);
		final var state = new EntityState<Object>(descriptor, null, registry, bus, time);
		final var invoker = sensor.invoker();
		final var registered = new RegisteredSensor(state, invoker);

		registry.register(state);
		registry.compute(state, () -> evaluate(registered));
	}

	/**
	 * Calls one computed sensor method, records what it reads and sets its result. Only the call
	 * is tracked. The observers of the new value run after it, so their reads are not
	 * dependencies of the sensor. A failed call keeps the last value, so one broken sensor does
	 * not stop the others.
	 *
	 * @param sensor the registered computed sensor
	 * @return The value or the exception of the call, with the entities the method read
	 */
	private static Tracked<Object> evaluate(final RegisteredSensor sensor) {

		final var state = sensor.state();
		final var invoker = sensor.invoker();
		final var tracked = ReadTracker.track(() -> invoker.invoke(null, NO_ARGUMENTS));

		switch (tracked) {
			case Success<Object> success -> state.set(success.value());
			case Failure<Object> failure -> Log.warnf(failure.error(), """
				Computed sensor %s failed, the value stays %s. The sensor will be computed \
				again when an entity it read changes.""", state.address(), state.get());
		}

		return tracked;
	}
}
