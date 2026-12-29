package com.github.sarxos.ha.mqtt;

import io.quarkus.runtime.annotations.ConfigPhase;
import io.quarkus.runtime.annotations.ConfigRoot;
import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;


/**
 * Settings of the Home Assistant integration, prefix {@code quarkus.iot-device.home-assistant}.
 * Validated at start.
 * <p>
 * Home Assistant finds the entities through MQTT discovery, and these settings control it. The
 * topics of states and commands work without Home Assistant too, so their settings are in
 * {@link MqttConfig}.
 */
@ConfigRoot(phase = ConfigPhase.RUN_TIME)
@ConfigMapping(prefix = "quarkus.iot-device.home-assistant")
public interface HomeAssistantConfig {

	/**
	 * Home Assistant discovery prefix.
	 *
	 * @return Discovery prefix without MQTT wildcards
	 */
	@WithDefault("homeassistant")
	@NotBlank(
		message = """
			Home Assistant discovery prefix must not be empty. \
			Set quarkus.iot-device.home-assistant.discovery-prefix to the prefix configured in \
			Home Assistant, by default homeassistant.""")
	@Pattern(
		regexp = "[^#+]+",
		message = """
			Home Assistant discovery prefix must not contain MQTT wildcards # or +, \
			but it is '${validatedValue}'. \
			Set quarkus.iot-device.home-assistant.discovery-prefix to the prefix configured in \
			Home Assistant, by default homeassistant.""")
	String discoveryPrefix();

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
