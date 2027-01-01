package com.github.sarxos.ha.mqtt;

import static org.apache.commons.lang3.StringUtils.split;

import java.util.Optional;

import org.apache.commons.lang3.Strings;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.runtime.EntityDescriptor;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Layout of topics.
 *
 * <pre>
 * &lt;root&gt;/&lt;device&gt;/&lt;entity&gt;/state      retained state
 * &lt;root&gt;/&lt;device&gt;/&lt;entity&gt;/set        commands from Home Assistant
 * &lt;root&gt;/&lt;device&gt;/&lt;event&gt;/event      events of a device, not retained
 * &lt;root&gt;/&lt;application&gt;/availability   online / offline (at stop, or last will)
 * &lt;root&gt;/&lt;application&gt;/&lt;device&gt;/availability
 *                                     online / offline (until the device is ready)
 * &lt;discovery&gt;/&lt;component&gt;/&lt;device&gt;/&lt;entity&gt;/config
 * &lt;discovery&gt;/status                  online / offline of Home Assistant
 * </pre>
 */
@Singleton
public class Topics {

	private static final String SEPARATOR = "/";

	/**
	 * Matches any single level of a topic in a subscription.
	 */
	private static final String ANY = "+";

	/**
	 * Settings of the transport - the root of the topics.
	 */
	@Inject
	MqttConfig mqttConfig;

	/**
	 * Settings of the Home Assistant integration - the discovery prefix.
	 */
	@Inject
	HomeAssistantConfig haConfig;

	@ConfigProperty(
		name = "quarkus.application.name",
		defaultValue = "ha")
	String application;

	/**
	 * Returns the retained state topic of an entity.
	 *
	 * @param address the entity address
	 * @return State topic
	 */
	public String state(final EntityAddress address) {
		return String.join(SEPARATOR, root(), address.device(), address.entity(), "state");
	}

	/**
	 * Returns the topic filter that matches the state topics of all entities. The channel
	 * {@code ha-restore} subscribes to it.
	 *
	 * @return Topic filter of states
	 */
	public String states() {
		return String.join(SEPARATOR, root(), ANY, ANY, "state");
	}

	/**
	 * Returns the command topic of an entity.
	 *
	 * @param address the entity address
	 * @return Command topic
	 */
	public String command(final EntityAddress address) {
		return String.join(SEPARATOR, root(), address.device(), address.entity(), "set");
	}

	/**
	 * Returns the availability topic of the application. The application publishes
	 * {@value AvailabilityUpdater#ONLINE_MSG} and {@value AvailabilityUpdater#OFFLINE_MSG} to it,
	 * and it is also the topic of the last will.
	 *
	 * @return Availability topic
	 */
	public String availability() {
		return String.join(SEPARATOR, root(), application, "availability");
	}

	/**
	 * Returns the availability topic of a device. The name of the application is in the topic,
	 * because a device can have the same identifier as its application has. Without it both would
	 * have the same topic.
	 *
	 * @param deviceId device identifier
	 * @return Availability topic of the device
	 */
	public String availability(final String deviceId) {
		return String.join(SEPARATOR, root(), application, deviceId, "availability");
	}

	/**
	 * Returns the topic of an event of a device. Its last level is {@code event}, so it never
	 * matches the state or command topic of an entity.
	 *
	 * @param deviceId device identifier
	 * @param eventId event identifier, unique in the device
	 * @return Event topic
	 */
	public String event(final String deviceId, final String eventId) {
		return String.join(SEPARATOR, root(), deviceId, eventId, "event");
	}

	/**
	 * Returns the Home Assistant discovery topic of an entity.
	 *
	 * @param entity the entity descriptor
	 * @return Discovery topic
	 */
	public String discovery(final EntityDescriptor entity) {

		final var component = entity
			.kind()
			.component();
		final var deviceId = entity
			.device()
			.id();

		return discovery(component, deviceId, entity.id());
	}

	/**
	 * Returns the Home Assistant discovery topic of an object of a device.
	 *
	 * @param component Home Assistant component, for example {@code sensor} or {@code event}
	 * @param deviceId device identifier
	 * @param objectId object identifier, unique in the device and the component
	 * @return Discovery topic
	 */
	public String discovery(final String component, final String deviceId, final String objectId) {
		return String.join(SEPARATOR, discoveryPrefix(), component, deviceId, objectId, "config");
	}

	/**
	 * Returns the topic filter that matches the discovery topics of all applications. The channel
	 * {@code ha-discovery} subscribes to it.
	 *
	 * @return Topic filter of discovery configs
	 */
	public String discoveries() {
		return String.join(SEPARATOR, discoveryPrefix(), ANY, ANY, ANY, "config");
	}

	/**
	 * Returns the status topic of Home Assistant. Home Assistant publishes {@code online} to it
	 * when it starts and when it connects to the broker again.
	 *
	 * @return Status topic
	 */
	public String status() {
		return String.join(SEPARATOR, discoveryPrefix(), "status");
	}

	/**
	 * Extracts the entity address from a topic {@code <root>/<device>/<entity>/<suffix>}.
	 *
	 * @param topic the topic
	 * @param suffix expected last level, for example {@code set}
	 * @return Entity address, or empty when the topic does not match
	 */
	public Optional<EntityAddress> parse(final String topic, final String suffix) {

		final var rootPrefix = root() + SEPARATOR;

		if (!Strings.CS.startsWith(topic, rootPrefix)) {
			return Optional.empty();
		}

		final var levels = split(topic.substring(rootPrefix.length()), SEPARATOR);

		// Below the root, entity topic has exactly three levels - device, entity and suffix.
		// Anything else, for example the availability topic, does not address an entity.

		if (levels.length != 3) {
			return Optional.empty();
		}

		final var deviceId = levels[0];
		final var entityId = levels[1];
		final var topicSuffix = levels[2];

		if (!topicSuffix.equals(suffix)) {
			return Optional.empty();
		}

		return Optional.of(new EntityAddress(deviceId, entityId));
	}

	private String root() {
		return mqttConfig.root();
	}

	private String discoveryPrefix() {
		return haConfig.discoveryPrefix();
	}
}
