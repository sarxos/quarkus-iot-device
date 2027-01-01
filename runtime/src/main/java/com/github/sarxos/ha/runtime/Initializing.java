package com.github.sarxos.ha.runtime;

import static com.github.sarxos.ha.utils.EntityUtils.isReducerEntity;
import static java.util.function.Predicate.not;
import static java.util.stream.Collectors.joining;
import static org.apache.commons.lang3.exception.ExceptionUtils.indexOfType;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.api.StateUnavailableException;
import com.github.sarxos.ha.api.Tick;
import com.github.sarxos.ha.runtime.DeviceMessage.Directive;
import com.github.sarxos.ha.runtime.DeviceMessage.ReadSensors;
import com.github.sarxos.ha.runtime.DeviceMessage.SetValue;
import com.github.sarxos.ha.runtime.DeviceMessage.StartDevice;
import com.github.sarxos.ha.utils.EntityUtils;

import io.quarkus.logging.Log;


/**
 * The behavior of a device that gets its first values. The code of the device runs only when all
 * its sensors have values, so an observer or a computed sensor never finds a sensor without a value
 * only because the application has just started. An observer of {@link Tick} is the only exception,
 * because time goes on also when the device waits.
 * <p>
 * The device gets ready in one go:
 * <ol>
 * <li>The values from before the restart are assigned.</li>
 * <li>All sensors are read, first the fields with a source, and then the sensor methods, because a
 * method can use a field. It happens after the restore, because a sensor method can use a setting,
 * for example an offset of the probe.</li>
 * <li>The computed sensors and the entities with {@code @When} are computed. The reducer waits for
 * {@link Running}.</li>
 * <li>The rules of the device are checked. When they reject the restored values, see below.</li>
 * <li>The device becomes {@link Running}. Only then the registry fires the changes.</li>
 * </ol>
 * When a sensor gives no value, because the read failed or gave {@code null}, the device stays in
 * this behavior. Such sensors are then read again on every tick, also when their own period is
 * longer, and the device gets ready by itself when all of them have values. Just before it, all
 * sensors are read again, so the device does not start with a value from the time when it waited. A
 * sensor that fails in this last read has only an old value, so the device waits for it too. There
 * is no time limit. A computed sensor that fails, and a sensor that the code of the device sets, do
 * not stop the start. When ticks are disabled, nothing can read a sensor again, so the device starts
 * without the missing values.
 * <p>
 * The values from before the restart come back in two groups:
 * <ol>
 * <li>The settings, which are the numbers and the switches, come back all together or not at all,
 * because they can depend on each other (eco below comfort). When they break a rule, all settings
 * keep their initial values. The author of the device makes sure that the initial values keep the
 * rules. When a reading or the state of the reducer breaks the rule without them, the settings are
 * not the reason, and they come back.</li>
 * <li>The state of the reducer comes back also when the settings are rejected. It can remember a
 * failure, for example a pump that ran dry, and a wrong setting must not start that pump
 * again.</li>
 * </ol>
 * First both groups are tried together. When they break a rule, all entities go back to their
 * initial values, to know what broke it. Then the state of the reducer is tried alone, and then the
 * settings on top of what is left. The state goes first, so in a conflict with a setting the failure
 * is the one that comes back. After each change of the settings the sensors are read again, because
 * their values can come from a setting.
 * <p>
 * Rules that are broken also without the restored values do not stop the start. A reading can break
 * a rule, for example when there is gas and the fan is off, and only a device that works can react
 * to it. The log gets a warning, and a command still takes effect only when its result keeps the
 * rules.
 * <p>
 * Not thread safe. The registry calls it only under its lock.
 */
final class Initializing implements DeviceBehavior {

	/**
	 * What the device checks next about the values from before the restart. The steps go in this
	 * order, and each of them happens once.
	 */
	private enum RestoreStep {

		/**
		 * Checks all values together. They are already assigned.
		 */
		CHECK_ALL,

		/**
		 * All values are back at the initial ones. Tries the state of the reducer alone, and then
		 * assigns the settings.
		 */
		TRY_STATE,

		/**
		 * Checks the settings, which are assigned again.
		 */
		CHECK_SETTINGS,

		/**
		 * Nothing more to check.
		 */
		DONE
	}

	private final String deviceId;

	/**
	 * Numbers and switches from before the restart, in wire format, by entity, in the order they
	 * came.
	 */
	private final Map<EntityState<?>, String> settings;

	/**
	 * State of the reducer from before the restart, in wire format. Empty when the device has no
	 * reducer, or when its state did not come or cannot be read.
	 */
	private final Map<EntityState<?>, String> reducerState;

	/**
	 * Values of the same entities before the restore.
	 */
	private final Map<EntityState<?>, Object> initial = new LinkedHashMap<>();

	/**
	 * Problems that are already in the log. The device tries again on ticks, and the same warning
	 * each time would hide everything else.
	 */
	private final Set<Object> reported = new HashSet<>();

	/**
	 * Sensors whose last read gave no value. They can have an old value from an earlier read.
	 */
	private final Set<EntityState<?>> failed = new HashSet<>();

	/**
	 * Why the settings could not be assigned, for example because one of them has a wrong format.
	 * Empty when they are assigned.
	 */
	private Optional<String> refusal = Optional.empty();

	/**
	 * What the device waits for, a part of the reason of each rejected command.
	 */
	private String obstacle = "It reads its sensors, so try again in a moment.";

	/**
	 * What to check next about the restored values.
	 */
	private RestoreStep step = RestoreStep.CHECK_ALL;

	/**
	 * Why all restored values together were rejected. Empty when they were not.
	 */
	private Optional<String> rejection = Optional.empty();

	/**
	 * Messages of the rules that are broken without the settings. Set before the settings are tried
	 * on their own, see {@link RestoreStep#CHECK_SETTINGS}.
	 */
	private Optional<String> brokenWithoutSettings = Optional.empty();

	/**
	 * True when the computed sensors can be computed, because the sensors have values.
	 */
	private boolean isComputing;

	/**
	 * Creates the behavior.
	 *
	 * @param deviceId device identifier
	 * @param received values from before the restart, in wire format, by entity
	 */
	Initializing(final String deviceId, final Map<EntityState<?>, String> received) {
		this.deviceId = deviceId;
		this.settings = select(received, not(EntityUtils::isReducerEntity));
		this.reducerState = select(received, EntityUtils::isReducerEntity);
	}

	@Override
	public Transition receive(final DeviceMessage message, final DeviceContext context) {
		return switch (message) {
			case SetValue _ -> Transition.stay(this, CommandResult.rejected(reason()));
			case StartDevice _ -> start(context);
			case ReadSensors read -> tryAgain(read.tick(), context);
			case Directive _ -> Transition.stay(this, CommandResult.rejected("The restore is over"));
		};
	}

	@Override
	public boolean isComputing(final EntityState<?> node) {
		return isComputing && !isReducerEntity(node);
	}

	private String reason() {
		return "The device is initializing. " + obstacle;
	}

	private Transition start(final DeviceContext context) {

		remember(settings);
		remember(reducerState);

		refusal = context.assign(settings);

		final var stateRefusal = context.assign(reducerState);

		if (stateRefusal.isPresent()) {
			warnRejected(reducerState, stateRefusal.get());
			reducerState.clear();
		}

		return getReady(context.sensors(), context);
	}

	private void remember(final Map<EntityState<?>, String> values) {
		values
			.keySet()
			.forEach(state -> initial.put(state, state.peek()));
	}

	private Transition tryAgain(final Tick tick, final DeviceContext context) {

		final var due = context
			.sensors()
			.stream()
			.filter(sensor -> isDue(sensor, tick))
			.toList();

		return getReady(due, context);
	}

	/**
	 * Tries to get the device ready.
	 *
	 * @param due the sensors to read now
	 * @param context access to the registry
	 * @return Transition to {@link Running}, or to this behavior when something is still missing
	 */
	private Transition getReady(final List<EntityState<?>> due, final DeviceContext context) {

		read(due, context);

		final var missing = context
			.sensors()
			.stream()
			.filter(this::isMissing)
			.toList();

		if (!missing.isEmpty() && context.isTicking()) {
			return waitFor("It waits for a value of %s.".formatted(addresses(missing)));
		}

		// The sensors that were not due have values from an earlier tick. They can be out of date, for
		// example the one that says that the probe is broken, when the probe has just come back.

		if (due.size() < context.sensors().size()) {
			return getReady(context.sensors(), context);
		}

		compute(context);

		// A sensor can use a setting, for example an offset of the probe. When the check changed the
		// settings, the readings made with the earlier ones are wrong.

		final var isUnchanged = checkRestored(context);

		if (!isUnchanged) {
			return getReady(context.sensors(), context);
		}

		final var broken = findBrokenRules(context);

		broken.ifPresent(this::warnBrokenRules);

		return Transition.become(Running.INSTANCE, CommandResult.accepted());
	}

	/**
	 * Checks whether the device must wait for a sensor. Its last read failed, or it was never read.
	 *
	 * @param sensor the sensor
	 * @return True when the sensor has no value, or only an old one
	 */
	private boolean isMissing(final EntityState<?> sensor) {
		return hasNoValue(sensor) || failed.contains(sensor);
	}

	private Transition waitFor(final String obstacle) {

		this.obstacle = obstacle;

		return Transition.stay(this, CommandResult.accepted());
	}

	private void warnBrokenRules(final String broken) {
		Log.warnf("""
			Device %s starts with values that break its rules. A command takes effect only when its \
			result keeps the rules. Broken rules - %s""",
			deviceId, broken);
	}

	private void compute(final DeviceContext context) {
		isComputing = true;
		context.compute();
	}

	/**
	 * Reads sensors. A sensor method can call another sensor that has no value yet, and then it
	 * fails. It is read again after the other sensors, as long as it helps. A sensor that fails for
	 * another reason, for example a disconnected probe, is read only once, because each read can be
	 * slow.
	 *
	 * @param sensors the sensors to read
	 * @param context access to the registry
	 */
	private void read(final List<EntityState<?>> sensors, final DeviceContext context) {

		sensors.forEach(failed::remove);

		var dependent = readOnce(sensors, context);
		var isProgress = !dependent.isEmpty();

		while (isProgress) {

			// The missing value can also be of a computed sensor.

			compute(context);

			final var remaining = readOnce(List.copyOf(dependent.keySet()), context);

			isProgress = !remaining.isEmpty() && remaining.size() < dependent.size();
			dependent = remaining;
		}

		dependent.forEach((sensor, error) -> fail(sensor, error, context));
	}

	/**
	 * Reads each of the sensors once.
	 *
	 * @param sensors the sensors to read
	 * @param context access to the registry
	 * @return The sensors that failed because another sensor has no value, with their errors
	 */
	private Map<EntityState<?>, Throwable> readOnce(
		final List<EntityState<?>> sensors,
		final DeviceContext context) {

		final var dependent = new LinkedHashMap<EntityState<?>, Throwable>();

		for (final var sensor : sensors) {

			final var error = sensor
				.resample()
				.orElse(null);

			final var isDependent = indexOfType(error, StateUnavailableException.class) >= 0;

			if (isDependent) {
				dependent.put(sensor, error);
			} else if (error != null || hasNoValue(sensor)) {
				fail(sensor, error, context);
			}
		}

		return dependent;
	}

	/**
	 * Remembers that the last read of a sensor gave no value.
	 *
	 * @param sensor the sensor
	 * @param error the error of the read, null when the source gave null
	 * @param context access to the registry
	 */
	private void fail(
		final EntityState<?> sensor,
		final Throwable error,
		final DeviceContext context) {

		failed.add(sensor);
		warnNoValue(sensor, error, context);
	}

	/**
	 * Warns, once for each sensor, that a read gave no value.
	 *
	 * @param sensor the sensor
	 * @param error the error of the read, null when the source gave null
	 * @param context access to the registry
	 */
	private void warnNoValue(
		final EntityState<?> sensor,
		final Throwable error,
		final DeviceContext context) {

		final var isNew = reported.add(sensor);

		if (!isNew) {
			return;
		}

		if (!context.isTicking()) {
			Log.warnf(error, """
				Sensor %s gave no value, and nothing reads it again, because ticks are disabled. \
				Device %s starts without this value. Set quarkus.iot-device.tick.enabled to true.""",
				sensor.address(), deviceId);
			return;
		}

		Log.warnf(error, """
			Sensor %s gave no value, so device %s does not start yet and rejects commands. The \
			sensor is read again on each tick, and this warning does not repeat.""",
			sensor.address(), deviceId);
	}

	/**
	 * Checks the rules of the device. A rule that fails with an exception, instead of a violation,
	 * counts as broken.
	 *
	 * @param context access to the registry
	 * @return Messages of the broken rules, empty when the device keeps all of them
	 */
	private Optional<String> findBrokenRules(final DeviceContext context) {
		try {
			return context.findBrokenRules();
		} catch (final RuntimeException | StackOverflowError e) {

			final var isNew = reported.add(e.toString());

			if (isNew) {
				Log.errorf(e, "Rules of device %s could not be checked", deviceId);
			}

			return Optional.of("A rule failed, the application log has the cause.");
		}
	}

	/**
	 * Makes the next step of the check of the values from before the restart.
	 *
	 * @param context access to the registry
	 * @return True when the settings did not change, false when the sensors must be read again
	 */
	private boolean checkRestored(final DeviceContext context) {
		return switch (step) {
			case CHECK_ALL -> checkAll(context);
			case TRY_STATE -> tryState(context);
			case CHECK_SETTINGS -> checkSettings(context);
			case DONE -> true;
		};
	}

	/**
	 * Checks all values from before the restart together. When the device rejects them, all of them
	 * go back to the initial values, and the next steps decide what comes back.
	 *
	 * @param context access to the registry
	 * @return True when the values stay, false when they went back to the initial ones
	 */
	private boolean checkAll(final DeviceContext context) {

		step = RestoreStep.DONE;

		final var hasNothing = settings.isEmpty() && reducerState.isEmpty();

		if (hasNothing) {
			return true;
		}

		rejection = refusal.or(() -> findBrokenRules(context));

		if (rejection.isEmpty()) {
			logRestored(settings);
			logRestored(reducerState);
			return true;
		}

		revert(settings, context);
		revert(reducerState, context);

		step = RestoreStep.TRY_STATE;

		return false;
	}

	/**
	 * Tries the state of the reducer alone, now that the sensors were read with the initial settings,
	 * and then assigns the settings again. When the same rules are broken with the initial values,
	 * the restored ones are not the reason, for example there is gas and the fan is off. All values
	 * come back at once then, because the device would otherwise forget the settings of the user and
	 * gain nothing. Settings that could not be assigned, for example because of a wrong format, stay
	 * rejected.
	 *
	 * @param context access to the registry
	 * @return True when the settings keep their initial values, false when they came back
	 */
	private boolean tryState(final DeviceContext context) {

		step = RestoreStep.DONE;

		final var reason = rejection.orElseThrow();
		final var broken = findBrokenRules(context);
		final var isBrokenAnyway = refusal.isEmpty() && broken.equals(rejection);

		if (isBrokenAnyway) {

			context.assign(settings);
			context.assign(reducerState);
			context.compute();

			logRestored(settings);
			logRestored(reducerState);

			return false;
		}

		if (!reducerState.isEmpty()) {
			restoreState(broken, context);
		}

		final var canTrySettings = refusal.isEmpty() && !settings.isEmpty();

		if (!canTrySettings) {
			warnRejected(settings, reason);
			return true;
		}

		brokenWithoutSettings = findBrokenRules(context);

		context.assign(settings);
		context.compute();

		step = RestoreStep.CHECK_SETTINGS;

		return false;
	}

	/**
	 * Checks the settings that came back on their own. They stay when all rules hold, or when the
	 * same rules are broken without them. Otherwise they are the reason, so they go back to the
	 * initial values.
	 *
	 * @param context access to the registry
	 * @return True when the settings stay, false when they went back to the initial ones
	 */
	private boolean checkSettings(final DeviceContext context) {

		step = RestoreStep.DONE;

		final var broken = findBrokenRules(context);
		final var isRestored = broken.isEmpty() || broken.equals(brokenWithoutSettings);

		if (isRestored) {
			logRestored(settings);
			return true;
		}

		revert(settings, context);
		warnRejected(settings, broken.get());

		return false;
	}

	/**
	 * Gives the entities the values that they had before the restore.
	 *
	 * @param values the restored values, by entity
	 * @param context access to the registry
	 */
	private void revert(final Map<EntityState<?>, String> values, final DeviceContext context) {

		final var earlier = new LinkedHashMap<EntityState<?>, Object>(initial);

		earlier
			.keySet()
			.retainAll(values.keySet());

		context.revert(earlier);
		context.compute();
	}

	/**
	 * Restores the state of the reducer alone, with the settings at their initial values.
	 * The state goes back too when it breaks a rule that holds without it. A rule that is broken
	 * anyway, for example by a reading, is not a reason to forget a failure.
	 *
	 * @param brokenBefore messages of the rules that are broken without the state
	 * @param context access to the registry
	 */
	private void restoreState(final Optional<String> brokenBefore, final DeviceContext context) {

		context.assign(reducerState);
		context.compute();

		final var broken = findBrokenRules(context);
		final var isRestored = broken.isEmpty() || broken.equals(brokenBefore);

		if (isRestored) {
			logRestored(reducerState);
			return;
		}

		revert(reducerState, context);
		warnRejected(reducerState, broken.get());
	}

	private void logRestored(final Map<EntityState<?>, String> values) {
		if (!values.isEmpty()) {
			Log.infof("Restored values of device %s from the broker - %s", deviceId, toLogFormat(values));
		}
	}

	private void warnRejected(final Map<EntityState<?>, String> values, final String reason) {
		if (!values.isEmpty()) {
			Log.warnf("""
				Values of device %s retained by the broker were rejected, so these entities keep \
				their initial values. Values - %s. Reason - %s""",
				deviceId, toLogFormat(values), reason);
		}
	}

	/**
	 * Selects the received values of some entities, in the order they came.
	 *
	 * @param values values in wire format, by entity
	 * @param filter selects the entities
	 * @return The selected values, in wire format, by entity
	 */
	private static Map<EntityState<?>, String> select(
		final Map<EntityState<?>, String> values,
		final Predicate<EntityState<?>> filter) {

		final var selected = new LinkedHashMap<EntityState<?>, String>();

		values.forEach((state, value) -> {
			if (filter.test(state)) {
				selected.put(state, value);
			}
		});

		return selected;
	}

	/**
	 * Checks whether a sensor must be read again on this tick. A missing sensor is read on every
	 * tick, because the device waits for it. The other sensors keep their period until the
	 * device can start, see {@link #getReady}. The first tick reads all sensors, like it does in a
	 * device that works.
	 *
	 * @param sensor the sensor
	 * @param tick the tick
	 * @return True when the sensor is due
	 */
	private boolean isDue(final EntityState<?> sensor, final Tick tick) {

		final var isFirst = tick.sequence() == 1;
		final var isAwaited = isMissing(sensor);

		if (isFirst || isAwaited) {
			return true;
		}

		final var every = sensor
			.descriptor()
			.every();

		return tick.every(every);
	}

	private static boolean hasNoValue(final EntityState<?> state) {
		return state.peek() == null;
	}

	private static String addresses(final List<EntityState<?>> states) {
		return states
			.stream()
			.map(EntityState::address)
			.map(EntityAddress::toString)
			.collect(joining(", "));
	}

	private static String toLogFormat(final Map<EntityState<?>, String> values) {
		return values
			.entrySet()
			.stream()
			.map(Initializing::toLogFormat)
			.collect(joining(", "));
	}

	/**
	 * Describes one value for a log, for example {@code eco_temperature=22}.
	 */
	private static String toLogFormat(final Map.Entry<EntityState<?>, String> entry) {

		final var id = entry
			.getKey()
			.id();

		return id + "=" + entry.getValue();
	}
}
