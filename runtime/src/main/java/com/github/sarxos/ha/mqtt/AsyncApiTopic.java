package com.github.sarxos.ha.mqtt;

import static com.github.sarxos.ha.projection.ValueSchema.STRING;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;


/**
 * One MQTT topic in the AsyncAPI document. AsyncAPI 3 describes a topic in two places, and this
 * record writes both:
 * <ul>
 * <li>A channel ({@link #channel()}) has the address of the topic and the payload.</li>
 * <li>An operation ({@link #operation()}) says what the application does with the channel, it sends
 * or receives. It points to the channel by the identifier, which is the same for both.</li>
 * </ul>
 * Created with {@link #builder()}.
 *
 * @author Bartosz Firyn (sarxos)
 * @param id identifier of the channel and of the operation, unique in the document
 * @param title short name
 * @param description what the topic is for
 * @param address the topic, with parameters in braces when it stands for many topics
 * @param parameters descriptions of the parameters by name, empty for one topic
 * @param action what the application does
 * @param retained whether the broker keeps the last message, only for sent messages
 * @param tag name of the group the topic belongs to, for example the device identifier
 * @param payload JSON Schema of the payload
 */
record AsyncApiTopic(
	String id,
	String title,
	String description,
	String address,
	Map<String, String> parameters,
	Action action,
	boolean retained,
	String tag,
	Map<String, Object> payload) {

	/**
	 * What the application does with a topic.
	 */
	enum Action {

		/**
		 * The application publishes messages.
		 */
		SEND("send"),

		/**
		 * The application subscribes to messages.
		 */
		RECEIVE("receive");

		private final String value;

		Action(final String value) {
			this.value = value;
		}

		/**
		 * Returns the name of the action in AsyncAPI.
		 *
		 * @return Name of the action
		 */
		String value() {
			return value;
		}
	}

	/**
	 * Identifier of the message in its channel. A channel has only one message.
	 */
	private static final String MESSAGE = "message";

	/**
	 * Version of the MQTT bindings, the part of AsyncAPI that describes QoS and retain.
	 */
	private static final String BINDING_VERSION = "0.2.0";

	/**
	 * Content type of a payload that is plain text, for example {@code ON}.
	 */
	private static final String TEXT = "text/plain";

	/**
	 * Content type of a payload that is a JSON document. A number, for example {@code 42.5}, is one
	 * too. Thanks to this the schema can have a range, which plain text cannot have.
	 */
	private static final String JSON = "application/json";

	/**
	 * Starts a new topic with builder.
	 *
	 * @return Empty builder
	 */
	static Builder builder() {
		return new Builder();
	}

	/**
	 * Writes the channel of this topic. The description is only in the operation, because viewers
	 * show both together, and then the same text would be there twice.
	 *
	 * @return Channel, in a stable key order
	 */
	Map<String, Object> channel() {

		final var isText = STRING.equals(payload.get("type"));
		final var contentType = isText ? TEXT : JSON;

		final var message = new LinkedHashMap<String, Object>();

		message.put("title", title);
		message.put("contentType", contentType);
		message.put("payload", payload);

		final var channel = new LinkedHashMap<String, Object>();

		channel.put("address", address);
		channel.put("title", title);
		channel.put("messages", Map.of(MESSAGE, message));

		if (!parameters.isEmpty()) {
			channel.put("parameters", describedParameters());
		}

		return channel;
	}

	/**
	 * Writes the operation of this topic. QoS and retain are there only for sent messages. For a
	 * received message the sender chooses them.
	 *
	 * @return Operation, in a stable key order
	 */
	Map<String, Object> operation() {

		final var operation = new LinkedHashMap<String, Object>();
		final var channel = "#/channels/" + id;

		operation.put("action", action.value());
		operation.put("channel", Map.of("$ref", channel));
		operation.put("title", title);
		operation.put("description", description);
		operation.put("tags", List.of(Map.of("name", tag)));

		if (action == Action.SEND) {
			operation.put("bindings", Map.of("mqtt", binding()));
		}

		return operation;
	}

	/**
	 * Writes how the application publishes messages.
	 *
	 * @return MQTT binding of the operation
	 */
	private Map<String, Object> binding() {

		final var binding = new LinkedHashMap<String, Object>();

		binding.put("qos", MqttPublisher.QOS.value());
		binding.put("retain", retained);
		binding.put("bindingVersion", BINDING_VERSION);

		return binding;
	}

	/**
	 * Writes the parameters of the address.
	 *
	 * @return Parameters by name
	 */
	private Map<String, Object> describedParameters() {

		final var described = new LinkedHashMap<String, Object>();

		parameters.forEach((name, description) -> described.put(name, Map.of("description", description)));

		return described;
	}

	/**
	 * Builder of {@link AsyncApiTopic}. A new builder makes a topic without parameters that is not
	 * retained.
	 */
	static final class Builder {

		private String id;
		private String title;
		private String description;
		private String address;
		private Map<String, String> parameters = Map.of();
		private Action action;
		private boolean retained;
		private String tag;
		private Map<String, Object> payload;

		private Builder() {
			// Created only by AsyncApiTopic.builder().
		}

		/**
		 * Sets the identifier of the channel and of the operation.
		 *
		 * @param id the identifier, unique in the document
		 * @return This builder
		 */
		Builder id(final String id) {
			this.id = id;
			return this;
		}

		/**
		 * Sets the short name.
		 *
		 * @param title the name
		 * @return This builder
		 */
		Builder title(final String title) {
			this.title = title;
			return this;
		}

		/**
		 * Sets what the topic is for.
		 *
		 * @param description the description
		 * @return This builder
		 */
		Builder description(final String description) {
			this.description = description;
			return this;
		}

		/**
		 * Sets the topic.
		 *
		 * @param address the topic, may have parameters in braces
		 * @return This builder
		 */
		Builder address(final String address) {
			this.address = address;
			return this;
		}

		/**
		 * Sets the parameters of the address.
		 *
		 * @param parameters the descriptions of the parameters by name
		 * @return This builder
		 */
		Builder parameters(final Map<String, String> parameters) {
			this.parameters = parameters;
			return this;
		}

		/**
		 * Says that the application publishes messages which the broker keeps, so a new subscriber
		 * gets the last one at once.
		 *
		 * @return This builder
		 */
		Builder sendRetained() {
			this.action = Action.SEND;
			this.retained = true;
			return this;
		}

		/**
		 * Says that the application publishes messages which only the current subscribers get.
		 *
		 * @return This builder
		 */
		Builder send() {
			this.action = Action.SEND;
			this.retained = false;
			return this;
		}

		/**
		 * Says that the application subscribes to messages.
		 *
		 * @return This builder
		 */
		Builder receive() {
			this.action = Action.RECEIVE;
			this.retained = false;
			return this;
		}

		/**
		 * Sets the group the topic belongs to.
		 *
		 * @param tag the name of the group
		 * @return This builder
		 */
		Builder tag(final String tag) {
			this.tag = tag;
			return this;
		}

		/**
		 * Sets the JSON Schema of the payload.
		 *
		 * @param payload the schema, with a {@code type}
		 * @return This builder
		 */
		Builder payload(final Map<String, Object> payload) {
			this.payload = payload;
			return this;
		}

		/**
		 * Creates the topic.
		 *
		 * @return New topic
		 */
		AsyncApiTopic build() {
			return new AsyncApiTopic(
				id, title, description,
				address, parameters,
				action, retained,
				tag, payload);
		}
	}
}
