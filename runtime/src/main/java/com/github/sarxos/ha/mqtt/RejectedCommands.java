package com.github.sarxos.ha.mqtt;

import static java.util.stream.Collectors.toSet;

import java.util.List;
import java.util.Set;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.github.sarxos.ha.runtime.CommandRejectedEvent;
import com.github.sarxos.ha.runtime.DeviceDescriptor;
import com.github.sarxos.ha.runtime.DeviceRegistry;

import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import tools.jackson.databind.ObjectMapper;


/**
 * Shows rejected commands in Home Assistant. Each device gets an event entity "Rejected command".
 * Each rejected command of the device fires an event with the entity, the value, the source and
 * the reason, so the user sees why the value went back, and an automation can react, for example
 * with a notification.
 * <p>
 * The events are not retained. An old rejection must not come again when Home Assistant or the
 * application restarts.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
class RejectedCommands {

	/**
	 * Identifier of the event entity in every device, also a level of its topics.
	 */
	static final String EVENT_ID = "rejected_command";

	/**
	 * Name of the event entity visible in Home Assistant.
	 */
	static final String NAME = "Rejected command";

	/**
	 * Type of the event, the only one this entity has.
	 */
	static final String EVENT_TYPE = "rejected";

	/**
	 * Home Assistant component of event entities.
	 */
	private static final String COMPONENT = "event";

	@Inject
	DeviceRegistry registry;

	@Inject
	MqttPublisher publisher;

	@Inject
	Topics topics;

	@Inject
	ObjectMapper mapper;

	/**
	 * Publishes the discovery config of the event entity of each device.
	 */
	void announce() {
		registry
			.devices()
			.forEach(this::publishDiscovery);
	}

	/**
	 * Returns the discovery topics of the event entities. They belong to the devices in the code,
	 * so they are not orphans.
	 *
	 * @return Discovery topics of the event entities, one for each device
	 */
	Set<String> configTopics() {
		return registry
			.devices()
			.stream()
			.map(this::configTopic)
			.collect(toSet());
	}

	/**
	 * Fires the event in Home Assistant for a rejected command.
	 *
	 * @param rejected the rejected command
	 */
	void onCommandRejected(@Observes final CommandRejectedEvent rejected) {

		final var address = rejected.address();
		final var topic = topics.event(address.device(), EVENT_ID);
		final var payload = new Payload(
			EVENT_TYPE,
			address.entity(),
			rejected.raw(),
			rejected.source(),
			rejected.reason());

		publisher.send(topic, mapper.writeValueAsString(payload));
	}

	private void publishDiscovery(final DeviceDescriptor device) {

		final var config = Discovery.event(device, EVENT_ID, NAME, List.of(EVENT_TYPE), topics);

		publisher.publish(configTopic(device), mapper.writeValueAsString(config));
	}

	private String configTopic(final DeviceDescriptor device) {
		return topics.discovery(COMPONENT, device.id(), EVENT_ID);
	}

	/**
	 * Payload of the event. Home Assistant takes the type from {@code event_type}, and shows the
	 * other fields as attributes of the event entity.
	 *
	 * @param eventType type of the event
	 * @param entity identifier of the entity the command was for
	 * @param value the rejected value in wire format
	 * @param source transport the command came from
	 * @param reason why the command was rejected
	 */
	record Payload(
		@JsonProperty("event_type") String eventType,
		@JsonProperty("entity") String entity,
		@JsonProperty("value") String value,
		@JsonProperty("source") String source,
		@JsonProperty("reason") String reason) {}
}
