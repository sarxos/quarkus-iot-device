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
	 * Who may open the WebSocket endpoint {@code /ws/device} and the service panel: allowed
	 * origins, host names and roles.
	 *
	 * @return Access settings
	 */
	AccessConfig access();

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
		 * Keep it enabled in production - ticks drive sampling sensors, the heartbeat and the end
		 * of the restore window. Without ticks values are not restored from the broker.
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
		 * How long to wait for retained {@code number} states from the broker after start. Until
		 * all values of a device come, or until the window ends, the commands of the device wait.
		 * Zero turns the restore off - the devices run at once with their initial values.
		 *
		 * @return Restore window
		 */
		@WithDefault("3s")
		Duration restoreWindow();

		/**
		 * Whether to remove entities that are no longer in the code from Home Assistant. At
		 * start, the retained discovery configs are collected until the restore window ends. A
		 * config is an orphan when its availability topic is the one of this application, and
		 * its topic belongs to no entity in the code - the entity or its device was removed, or
		 * the entity changed its type. Each orphan gets an empty retained config, so Home
		 * Assistant removes it, and an empty retained state. A warning lists the orphans.
		 * <p>
		 * The availability topic contains {@code quarkus.application.name}. Thus give each
		 * application a unique name within the topic root, otherwise one application removes
		 * the entities of the other. After a rename, the configs with the old name are not
		 * recognized as own, so entities removed in the same release stay in Home Assistant and
		 * must be deleted there by hand.
		 * <p>
		 * Only the configs that come within the restore window are checked. When the connection
		 * to the broker is late, the orphans stay until the next start.
		 *
		 * @return True to remove orphans, the default
		 */
		@WithDefault("true")
		boolean removeOrphans();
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
