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
 * Settings of the MQTT transport, prefix {@code quarkus.iot-device.mqtt}. Validated at start.
 * <p>
 * Only settings that every MQTT client of the devices needs are here. The settings that matter only
 * with Home Assistant are in {@link HomeAssistantConfig}.
 */
@ConfigRoot(phase = ConfigPhase.RUN_TIME)
@ConfigMapping(prefix = "quarkus.iot-device.mqtt")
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
			Set quarkus.iot-device.mqtt.root to a plain topic name, for example home.""")
	@Pattern(
		regexp = "[^#+]+",
		message = """
			Topic root of devices must not contain MQTT wildcards # or +, but it is '${validatedValue}'. \
			Set quarkus.iot-device.mqtt.root to a plain topic name, for example home.""")
	String root();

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
			Set quarkus.iot-device.mqtt.heartbeat to a longer duration, for example 60s.""")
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
}
