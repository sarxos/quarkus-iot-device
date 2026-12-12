package com.github.sarxos.ha.runtime;

import static com.github.sarxos.ha.runtime.SensorSampler.REGISTRATION_PRIORITY;
import static java.time.Duration.ofNanos;

import java.time.Duration;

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

	@Inject
	HaConfig config;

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
	 * Calls one computed sensor method and records what it reads. Only the call is tracked. The
	 * registry sets the result later, after it links the dependencies, so the reads of the
	 * observers of the new value are not dependencies of the sensor. A failed call is logged and
	 * keeps the last value, so one broken sensor does not stop the others. A slow call is also
	 * logged, because the call runs under the registry lock.
	 *
	 * @param sensor the registered computed sensor
	 * @return The value or the exception of the call, with the entities the method read
	 */
	private Tracked<Object> evaluate(final RegisteredSensor sensor) {

		final var state = sensor.state();
		final var invoker = sensor.invoker();

		final var start = time.nanoTime();
		final var tracked = ReadTracker.track(() -> invoker.invoke(null, NO_ARGUMENTS));
		final var elapsed = elapsedSince(start);

		warnWhenSlow(state, elapsed);

		switch (tracked) {
			case Success<Object> success -> warnWhenNoReads(state, success);
			case Failure<Object> failure -> warnFailure(state, failure);
		}

		return tracked;
	}

	/**
	 * Measures the time from the start until now. The time comes from the {@link TimeService},
	 * so tests can control it.
	 *
	 * @param start the monotonic time at the start, from {@link TimeService#nanoTime()}
	 * @return Duration from the start until now
	 */
	private Duration elapsedSince(final long start) {

		final var end = time.nanoTime();
		final var elapsed = ofNanos(end - start);

		return elapsed;
	}

	/**
	 * Warns when a computed sensor method took longer than {@code ha.computed.slow-threshold}.
	 * The method runs under the registry lock, so all other changes and reads of the registry
	 * wait for it. The warning comes for each slow call, because a slow call is a real problem
	 * each time it happens.
	 *
	 * @param state the state of the computed sensor
	 * @param elapsed how long the method took
	 */
	private void warnWhenSlow(final EntityState<Object> state, final Duration elapsed) {

		final var threshold = config
			.computed()
			.slowThreshold();

		final var isSlow = elapsed.compareTo(threshold) > 0;

		if (!isSlow) {
			return;
		}

		final var address = state.address();
		final var elapsedMillis = elapsed.toMillis();
		final var thresholdMillis = threshold.toMillis();
		final var message = """
			Computed sensor %s took %s ms, more than %s ms. The sensor method runs under \
			the registry lock, and all other changes wait for it. Make the method fast and \
			without IO (files, network, hardware). Read IO in a sampling sensor with every."""
			.formatted(address, elapsedMillis, thresholdMillis);

		Log.warn(message);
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
	 * Warns that a computed sensor method failed. The sensor keeps its last value.
	 *
	 * @param state the state of the computed sensor
	 * @param failure the result of the computation
	 */
	private static void warnFailure(final EntityState<Object> state, final Failure<Object> failure) {
		Log.warnf(failure.error(), """
			Computed sensor %s failed, the value stays %s. The sensor will be computed \
			again when an entity it read changes.""", state.address(), state.get());
	}
}
