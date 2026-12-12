package com.github.sarxos.ha.runtime;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;

import org.hibernate.validator.constraints.time.DurationMin;

import com.github.sarxos.ha.api.Tick;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;


/**
 * Configuration of the framework, prefix {@code ha}. Validated at start.
 *
 * @author Bartosz Firyn (sarxos)
 */
@ConfigMapping(prefix = "ha")
public interface HaConfig {

	/**
	 * Settings of {@link Tick} events.
	 *
	 * @return Tick settings
	 */
	TickConfig tick();

	/**
	 * Settings of the MQTT transport.
	 *
	 * @return MQTT settings
	 */
	MqttConfig mqtt();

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
	 * Per entity settings, keyed by entity identifier, for example
	 * {@code ha.entities.upper_level.initial=85}.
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
				Set ha.tick.period to a longer duration, for example 1s.""")
		Duration period();

		/**
		 * Whether the scheduler fires ticks. Disabled by the test kit, which fires ticks itself.
		 *
		 * @return True when ticks are fired by the scheduler
		 */
		@WithDefault("true")
		boolean enabled();
	}

	/**
	 * Settings of the MQTT transport.
	 */
	interface MqttConfig {

		/**
		 * Root of device topics, {@code <root>/<device>/<entity>/state|set}.
		 *
		 * @return Topic root without MQTT wildcards
		 */
		@WithDefault("home")
		@NotBlank(
			message = """
				Topic root of devices must not be empty. \
				Set ha.mqtt.root to a plain topic name, for example home.""")
		@Pattern(
			regexp = "[^#+]+",
			message = """
				Topic root of devices must not contain MQTT wildcards # or +, but it is '${validatedValue}'. \
				Set ha.mqtt.root to a plain topic name, for example home.""")
		String root();

		/**
		 * Home Assistant discovery prefix.
		 *
		 * @return Discovery prefix without MQTT wildcards
		 */
		@WithDefault("homeassistant")
		@NotBlank(
			message = """
				Home Assistant discovery prefix must not be empty. \
				Set ha.mqtt.discovery-prefix to the prefix configured in Home Assistant, \
				by default homeassistant.""")
		@Pattern(
			regexp = "[^#+]+",
			message = """
				Home Assistant discovery prefix must not contain MQTT wildcards # or +, \
				but it is '${validatedValue}'. \
				Set ha.mqtt.discovery-prefix to the prefix configured in Home Assistant, \
				by default homeassistant.""")
		String discoveryPrefix();

		/**
		 * How often availability and all states are published again.
		 *
		 * @return Heartbeat period, at least 1 s
		 */
		@WithDefault("60s")
		@DurationMin(
			seconds = 1,
			message = """
				MQTT heartbeat must be at least 1 second. \
				Set ha.mqtt.heartbeat to a longer duration, for example 60s.""")
		Duration heartbeat();

		/**
		 * How long to wait for retained {@code number} states from the broker after start.
		 *
		 * @return Restore window
		 */
		@WithDefault("3s")
		Duration restoreWindow();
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
				Set ha.computed.max-rounds to a larger number, for example 100.""")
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
				Set ha.computed.slow-threshold to a longer duration, for example 50ms.""")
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
