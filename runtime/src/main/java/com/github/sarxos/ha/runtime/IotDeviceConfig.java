package com.github.sarxos.ha.runtime;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;

import org.hibernate.validator.constraints.time.DurationMin;

import com.github.sarxos.ha.api.Tick;

import io.quarkus.runtime.annotations.ConfigPhase;
import io.quarkus.runtime.annotations.ConfigRoot;
import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;
import jakarta.validation.constraints.Min;


/**
 * Configuration of the framework, prefix {@code quarkus.iot-device}. Validated at start.
 * <p>
 * Only settings that make sense for every device are here. A transport has its own config root in
 * its own package, for example the MQTT transport, so it can move to another extension without a
 * change of its keys. For the same reason, never add a map without a name to this root. It would
 * take the keys of the transports as its entries.
 */
@ConfigRoot(phase = ConfigPhase.RUN_TIME)
@ConfigMapping(prefix = "quarkus.iot-device")
public interface IotDeviceConfig {

	/**
	 * Settings of {@link Tick} events.
	 *
	 * @return Tick settings
	 */
	TickConfig tick();

	/**
	 * Settings of overrides of read-only entities.
	 *
	 * @return Override settings
	 */
	OverridesConfig overrides();

	/**
	 * Settings of computed sensors.
	 *
	 * @return Computed sensor settings
	 */
	ComputedConfig computed();

	/**
	 * Who may open the WebSocket endpoint {@code /ws/device} and the service panel: allowed
	 * origins, host names and roles.
	 *
	 * @return Access settings
	 */
	AccessConfig access();

	/**
	 * Per entity settings, keyed by entity identifier, for example
	 * {@code quarkus.iot-device.entities.upper_level.initial=85}.
	 *
	 * @return Entity settings by entity identifier
	 */
	Map<String, EntityConfig> entities();

	/**
	 * Settings of {@link Tick} events.
	 */
	interface TickConfig {

		/**
		 * Time between ticks.
		 *
		 * @return Tick period, at least 10 ms
		 */
		@WithDefault("1s")
		@DurationMin(
			millis = 10,
			message = """
				Tick period must be at least 10 milliseconds. \
				Set quarkus.iot-device.tick.period to a longer duration, for example 1s.""")
		Duration period();

		/**
		 * Whether the scheduler fires ticks. Disabled by the test kit, which fires ticks itself.
		 * Keep it enabled in production - ticks drive sampling sensors, the heartbeat and the end
		 * of the restore window. Without ticks values are not restored from the broker.
		 *
		 * @return True when ticks are fired by the scheduler
		 */
		@WithDefault("true")
		boolean enabled();
	}

	/**
	 * Settings of overrides of read-only entities.
	 */
	interface OverridesConfig {

		/**
		 * Whether commands on read-only sensors are allowed. Such a command overrides the measured
		 * value (simulation), and an empty value removes the override. Never enable with real
		 * hardware in charge.
		 *
		 * @return True when overrides are allowed
		 */
		@WithDefault("false")
		boolean enabled();
	}

	/**
	 * Settings of computed sensors.
	 */
	interface ComputedConfig {

		/**
		 * How many rounds of computation one transaction can have. A round computes all dirty
		 * sensors. A synchronous observer can make a sensor dirty again, which needs one more
		 * round. More rounds than this limit mean a loop, so the registry stops the computation.
		 *
		 * @return Max number of rounds, at least 1
		 */
		@WithDefault("100")
		@Min(
			value = 1,
			message = """
				Max rounds of computation must be at least 1. \
				Set quarkus.iot-device.computed.max-rounds to a larger number, for example 100.""")
		int maxRounds();

		/**
		 * How long one computation can take before the framework warns about it. A computed
		 * sensor method runs under the registry lock, so a slow method blocks all other changes
		 * and reads of the registry.
		 *
		 * @return Time limit of one computation, at least 1 ms
		 */
		@WithDefault("50ms")
		@DurationMin(
			millis = 1,
			message = """
				Slow threshold of computation must be at least 1 millisecond. \
				Set quarkus.iot-device.computed.slow-threshold to a longer duration, for example \
				50ms.""")
		Duration slowThreshold();
	}

	/**
	 * Settings of a single entity.
	 */
	interface EntityConfig {

		/**
		 * Initial value of a number, replaces the one declared in the annotation.
		 *
		 * @return Initial value, empty when not configured
		 */
		Optional<Double> initial();
	}
}
