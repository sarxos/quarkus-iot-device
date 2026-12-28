package com.github.sarxos.ha.mqtt;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import io.smallrye.common.annotation.Identifier;
import io.smallrye.reactive.messaging.mqtt.session.MqttClientSessionOptions;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;


/**
 * MQTT client options shared by all {@code ha-*} channels. The connector configuration does not
 * offer the last will topic and message, so {@link AvailabilityUpdater} adds them to these options.
 * Host, port and credentials still come from {@code mp.messaging.connector.smallrye-mqtt.*}. A
 * fixed client identifier makes all channels share one connection.
 */
@Singleton
public class MqttClientOptionsProducer {

	/**
	 * Name of the options bean, referenced by {@code client-options-name} of every channel.
	 */
	public static final String NAME = "ha-mqtt";

	@ConfigProperty(
		name = "quarkus.application.name",
		defaultValue = "ha")
	String application;

	/**
	 * Creates client options with the client identifier.
	 *
	 * @return Client options
	 */
	@Produces
	@Singleton
	@Identifier(NAME)
	MqttClientSessionOptions options() {

		final var options = new MqttClientSessionOptions();

		options.setClientId(application);

		return options;
	}
}
