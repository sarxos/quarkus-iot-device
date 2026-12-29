package com.github.sarxos.ha.testkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.time.Duration;

import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.api.Transient;
import com.github.sarxos.ha.runtime.CommandResult;
import com.github.sarxos.ha.runtime.DeviceDescriptor;
import com.github.sarxos.ha.runtime.DeviceRegistry;
import com.github.sarxos.ha.runtime.EntityState;
import com.github.sarxos.ha.runtime.IotDeviceConfig;
import com.github.sarxos.ha.runtime.Ticker;
import com.github.sarxos.ha.utils.EntityUtils;


/**
 * Drives one device in a {@code @QuarkusTest}. It holds sensors at given values, sends commands
 * like a transport, moves time and checks entity values.
 *
 * <pre>
 * import static com.example.BarrelGuardianMeta.Entities.LIQUID_LEVEL;
 * import static com.example.BarrelGuardianMeta.Entities.PUMP;
 *
 * &#64;Inject
 * DeviceProbe&lt;BarrelGuardian&gt; probe;
 *
 * probe
 * 	.hold(LIQUID_LEVEL, 85.0)
 * 	.advance(Duration.ofSeconds(1))
 * 	.expect(PUMP, true);
 * </pre>
 *
 * Entity identifiers come from the device metamodel, which the annotation processor generates
 * (module {@code quarkus-home-assistant-processor}). A plain text like {@code "pump"} also works,
 * but a typo in it fails only when the test runs.
 *
 * Time moves only through {@link #advance(Duration)} and {@link #tick()}. Time jumps by one tick
 * period and one tick is fired, until the whole duration has passed.
 *
 * @param <D> type of the device bean
 */
public final class DeviceProbe<D> {

	/**
	 * Source of changes made by the probe. Counts as external, like a transport.
	 */
	public static final String SOURCE = "probe";

	private final DeviceDescriptor device;
	private final DeviceRegistry registry;
	private final TestTimeService time;
	private final Ticker ticker;
	private final IotDeviceConfig config;
	private final RetainedStates retainedStates;

	DeviceProbe(
		final DeviceDescriptor device,
		final DeviceRegistry registry,
		final TestTimeService time,
		final Ticker ticker,
		final IotDeviceConfig config,
		final RetainedStates retainedStates) {

		this.device = device;
		this.registry = registry;
		this.time = time;
		this.ticker = ticker;
		this.config = config;
		this.retainedStates = retainedStates;
	}

	/**
	 * Sets an entity value as an external change, for example a manual pump switch.
	 *
	 * @param entity entity identifier
	 * @param value the new value, of the entity value type
	 * @return This probe
	 */
	public DeviceProbe<D> set(final String entity, final Object value) {
		state(entity).updateRaw(value, SOURCE);
		return this;
	}

	/**
	 * Holds an entity at the given value, ignoring what the application sets, for example a sampled
	 * sensor.
	 *
	 * @param entity entity identifier
	 * @param value the held value, of the entity value type
	 * @return This probe
	 */
	public DeviceProbe<D> hold(final String entity, final Object value) {
		state(entity).overrideRaw(value, SOURCE);
		return this;
	}

	/**
	 * Releases an entity held with {@link #hold(String, Object)}. A sampling entity and a
	 * sampling sensor method read their source once before the release, so the value after it is
	 * fresh. A test double with scripted readings gives one reading to the release.
	 *
	 * @param entity entity identifier
	 * @return This probe
	 */
	public DeviceProbe<D> release(final String entity) {
		state(entity).clearOverride(SOURCE);
		return this;
	}

	/**
	 * Sends a command in wire format, exactly as Home Assistant or the UI would.
	 *
	 * @param entity entity identifier
	 * @param raw value in wire format
	 * @return Accepted or rejected with a reason
	 */
	public CommandResult command(final String entity, final String raw) {
		return registry.command(address(entity), raw, SOURCE);
	}

	/**
	 * Sends a command and fails when it is rejected.
	 *
	 * @param entity entity identifier
	 * @param raw value in wire format
	 * @return This probe
	 */
	public DeviceProbe<D> accept(final String entity, final String raw) {

		final var result = command(entity, raw);

		assertThat(result)
			.as(() -> describe(entity, raw, "accepted"))
			.isInstanceOf(CommandResult.Accepted.class);

		return this;
	}

	/**
	 * Sends a command and fails when it is accepted.
	 *
	 * @param entity entity identifier
	 * @param raw value in wire format
	 * @return This probe
	 */
	public DeviceProbe<D> reject(final String entity, final String raw) {

		final var result = command(entity, raw);

		assertThat(result)
			.as(() -> describe(entity, raw, "rejected"))
			.isInstanceOf(CommandResult.Rejected.class);

		return this;
	}

	/**
	 * Delivers a value that the broker retained before the restart of the application. The test
	 * needs the {@link RestartProfile}, because without it the devices do not wait for retained
	 * values.
	 * <p>
	 * The device gets its values back together, when the last entity that waits for one has it. So
	 * restore every switch and number of the device first, and check the values after that. An
	 * entity that must not come back, for example one with
	 * {@link Transient}, ignores the value.
	 *
	 * @param entity entity identifier
	 * @param raw value in wire format
	 * @return This probe
	 */
	public DeviceProbe<D> restore(final String entity, final String raw) {
		retainedStates.deliver(address(entity), raw);
		return this;
	}

	/**
	 * Returns the current value of an entity.
	 *
	 * @param <T> type of the entity value
	 * @param entity entity identifier
	 * @return Current value
	 */
	@SuppressWarnings("unchecked")
	public <T> T get(final String entity) {
		return (T) state(entity).get();
	}

	/**
	 * Asserts an entity value. Numbers are compared by value, so {@code 80} equals {@code 80.0}.
	 *
	 * @param entity entity identifier
	 * @param expected the expected value
	 * @return This probe
	 */
	public DeviceProbe<D> expect(final String entity, final Object expected) {

		final var actual = state(entity).get();

		if (expected instanceof Number expectedNumber && actual instanceof Number actualNumber) {
			assertThat(actualNumber.doubleValue())
				.as(() -> "Value of " + entity)
				.isCloseTo(expectedNumber.doubleValue(), within(1e-9));
		} else {
			assertThat(actual)
				.as(() -> "Value of " + entity)
				.isEqualTo(expected);
		}

		return this;
	}

	/**
	 * Asserts the class of the current state of the reducer of the device. Only the class is
	 * compared, because a state often holds a time, for example {@code Watering(since)}.
	 *
	 * @param expected the expected class of the state, for example {@code Heater.Heating.class}
	 * @return This probe
	 */
	public DeviceProbe<D> expectState(final Class<?> expected) {

		final var state = state();

		assertThat(state)
			.as(() -> "State of the reducer of " + device.id())
			.isInstanceOf(expected);

		return this;
	}

	/**
	 * Returns the current state of the reducer of the device.
	 *
	 * @param <S> type of the state
	 * @return The current state
	 * @throws AssertionError when the device has no reducer
	 */
	@SuppressWarnings("unchecked")
	public <S> S state() {
		return (S) registry
			.entities(device.id())
			.stream()
			.filter(EntityUtils::isReducerEntity)
			.findFirst()
			.map(EntityState::get)
			.orElseThrow(() -> new AssertionError("Device " + device.id() + " has no @Reducer"));
	}

	/**
	 * Moves time forward tick by tick, until the whole duration has passed. A duration that is not
	 * a whole number of tick periods is rounded up.
	 *
	 * @param duration how far to move, zero or negative does nothing
	 * @return This probe
	 */
	public DeviceProbe<D> advance(final Duration duration) {

		if (!duration.isPositive()) {
			return this;
		}

		final var period = tickPeriod();
		var passed = Duration.ZERO;

		do {
			tick();
			passed = passed.plus(period);
		} while (passed.compareTo(duration) < 0);

		return this;
	}

	/**
	 * Moves time by one tick period and fires one tick.
	 *
	 * @return This probe
	 */
	public DeviceProbe<D> tick() {

		time.advance(tickPeriod());
		ticker.fire();

		return this;
	}

	/**
	 * Returns the identifier of the probed device.
	 *
	 * @return Device identifier
	 */
	public String deviceId() {
		return device.id();
	}

	private EntityState<?> state(final String entity) {
		return registry
			.findEntity(address(entity))
			.orElseThrow(() -> new AssertionError("Device " + device.id() + " has no entity " + entity));
	}

	private EntityAddress address(final String entity) {
		return new EntityAddress(device.id(), entity);
	}

	private Duration tickPeriod() {
		return config
			.tick()
			.period();
	}

	private static String describe(final String entity, final String raw, final String outcome) {
		return "Command " + entity + "=" + raw + " should be " + outcome;
	}
}
