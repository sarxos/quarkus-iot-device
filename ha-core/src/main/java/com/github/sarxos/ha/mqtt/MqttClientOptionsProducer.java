package com.github.sarxos.ha.mqtt;

import static io.vertx.core.buffer.Buffer.buffer;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import io.smallrye.common.annotation.Identifier;
import io.smallrye.reactive.messaging.mqtt.session.MqttClientSessionOptions;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * MQTT client options shared by all {@code ha-*} channels. The connector configuration does not
 * offer the last will topic and message, so they are set here. Host, port and credentials still
 * come from {@code mp.messaging.connector.smallrye-mqtt.*}. A fixed client identifier makes all
 * channels share one connection.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
public class MqttClientOptionsProducer {

	/**
	 * Name of the options bean, referenced by {@code client-options-name} of every channel.
	 */
	public static final String NAME = "ha-mqtt";

	@Inject
	Topics topics;

	@ConfigProperty(
		name = "quarkus.application.name",
		defaultValue = "ha")
	String application;

	/**
	 * Creates the client options with the last will: retained {@code offline} on the availability
	 * topic.
	 *
	 * @return Client options
	 */
	@Produces
	@Singleton
	@Identifier(NAME)
	MqttClientSessionOptions options() {

		final var options = new MqttClientSessionOptions();

		options.setClientId(application);
		options.setWillFlag(true);
		options.setWillTopic(topics.availability());
		options.setWillMessageBytes(buffer(MqttTransport.OFFLINE));
		options.setWillQoS(1);
		options.setWillRetain(true);

		return options;
	}
}
