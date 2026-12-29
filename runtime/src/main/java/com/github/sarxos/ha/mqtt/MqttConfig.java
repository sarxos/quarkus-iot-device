package com.github.sarxos.ha.mqtt;

import java.time.Duration;

import org.hibernate.validator.constraints.time.DurationMin;

import io.quarkus.runtime.annotations.ConfigPhase;
import io.quarkus.runtime.annotations.ConfigRoot;
import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;


/**
 * Settings of the MQTT transport, prefix {@code ha.mqtt}. Validated at start.
 */
@ConfigRoot(phase = ConfigPhase.RUN_TIME)
@ConfigMapping(prefix = "ha.mqtt")
public interface MqttConfig {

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
