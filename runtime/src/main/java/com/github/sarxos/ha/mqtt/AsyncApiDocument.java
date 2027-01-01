package com.github.sarxos.ha.mqtt;

import static com.github.sarxos.ha.mqtt.AvailabilityUpdater.OFFLINE_MSG;
import static com.github.sarxos.ha.mqtt.AvailabilityUpdater.ONLINE_MSG;
import static com.github.sarxos.ha.projection.ValueSchema.STRING;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.projection.DeviceView;
import com.github.sarxos.ha.projection.EntityView;
import com.github.sarxos.ha.projection.ModelView;
import com.github.sarxos.ha.projection.ValueSchema;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import tools.jackson.databind.ObjectMapper;


/**
 * Makes the AsyncAPI document of the application. The document describes the MQTT topics of all
 * devices, so a client other than Home Assistant knows what to subscribe to, where to send a
 * command and what the payload looks like. For MQTT it is what OpenAPI is for REST.
 * <p>
 * The devices come from {@link ModelView}, the same model that the service panel and the dashboard
 * cards show, and the addresses come from {@link Topics}. The document is made at runtime, not at
 * build time, because the addresses depend on the runtime configuration, for example
 * {@code quarkus.iot-device.mqtt.root}.
 * <p>
 * The document does not tell where the broker is or how to log in. This belongs to the
 * configuration of the application.
 */
@Singleton
public class AsyncApiDocument {

	/**
	 * Version of AsyncAPI. In version 3 an operation says what the application itself does, sends
	 * or receives. In version 2 it said what a client may do, which was easy to read the wrong way.
	 */
	private static final String ASYNCAPI_VERSION = "3.0.0";

	/**
	 * Group of the topics that belong to the application as a whole. A device has a group with its
	 * identifier. An identifier has no dash, so it never gives the name of this group or of
	 * {@link #HOME_ASSISTANT_TAG}.
	 */
	private static final String APPLICATION_TAG = "whole-application";

	/**
	 * Group of the topics that only Home Assistant needs.
	 */
	private static final String HOME_ASSISTANT_TAG = "home-assistant";

	/**
	 * Description of the whole document.
	 */
	private static final String DESCRIPTION = """
		MQTT topics of the devices in this application. An operation says what the application \
		does - it sends states and receives commands. A client does the opposite.""";

	/**
	 * Description of a state topic.
	 */
	private static final String STATE_DESCRIPTION = """
		Current value. The broker keeps the last one, so a new subscriber gets it at once.""";

	/**
	 * Description of a state topic of a number, which has a range of commands.
	 */
	private static final String NUMBER_STATE_DESCRIPTION = STATE_DESCRIPTION
		+ " The range of commands does not limit it, because the device itself can set any value.";

	/**
	 * Description of a command topic.
	 */
	private static final String COMMAND_DESCRIPTION = """
		Command that sets the value. Do not send it as a retained message, because the broker would \
		send it again after each restart of the application. The application publishes the new value \
		to the state topic. A rejected command does not change the value, and the application \
		sends the reason as an event of the device.""";

	/**
	 * Description of the rejected command events.
	 */
	private static final String REJECTED_DESCRIPTION = """
		Event for each rejected command of the device, with the reason.""";

	/**
	 * Description of the availability topic.
	 */
	private static final String AVAILABILITY_DESCRIPTION = """
		Whether the application works. The application publishes offline when it stops. The broker \
		publishes offline itself when it loses the connection with the application.""";

	/**
	 * Description of the availability topic of a device.
	 */
	private static final String DEVICE_AVAILABILITY_DESCRIPTION = """
		Whether the device is ready. The application publishes offline when it starts, and online \
		when all sensors of the device have values. Until then the device rejects commands, and its \
		states can be from before the restart. This topic can stay online when the application does \
		not work, so check the availability of the application too.""";

	/**
	 * Description of the discovery topics.
	 */
	private static final String DISCOVERY_DESCRIPTION = """
		Description of an entity for Home Assistant, one topic for each entity. An empty message \
		removes the entity. Other clients do not need it.""";

	/**
	 * Description of the status topic of Home Assistant.
	 */
	private static final String STATUS_DESCRIPTION = """
		Whether Home Assistant works. After online the application publishes everything again.""";

	/**
	 * Parameters of the discovery topic, with their descriptions.
	 */
	private static final Map<String, String> DISCOVERY_PARAMETERS = discoveryParameters();

	@Inject
	ModelView model;

	@Inject
	Topics topics;

	@Inject
	ObjectMapper mapper;

	@ConfigProperty(
		name = "quarkus.application.name",
		defaultValue = "ha")
	String application;

	@ConfigProperty(
		name = "quarkus.application.version",
		defaultValue = "1.0.0")
	String version;

	/**
	 * Makes the document for the devices and the configuration of this application. The JSON has
	 * new lines and indents, because people read it too.
	 *
	 * @return Document as JSON
	 */
	public String json() {

		final var devices = model.devices();
		final var channels = new LinkedHashMap<String, Object>();
		final var operations = new LinkedHashMap<String, Object>();

		topics(devices).forEach(topic -> {
			channels.put(topic.id(), topic.channel());
			operations.put(topic.id(), topic.operation());
		});

		final var document = new LinkedHashMap<String, Object>();

		document.put("asyncapi", ASYNCAPI_VERSION);
		document.put("info", info(devices));
		document.put("channels", channels);
		document.put("operations", operations);

		return mapper
			.writerWithDefaultPrettyPrinter()
			.writeValueAsString(document);
	}

	/**
	 * Describes the application and the groups of topics.
	 *
	 * @param devices the views of all devices
	 * @return Info section of the document
	 */
	private Map<String, Object> info(final List<DeviceView> devices) {

		final var tags = Stream.concat(
			devices
				.stream()
				.map(device -> tag(device.id(), device.name())),
			Stream.of(
				tag(APPLICATION_TAG, "Topics of the whole application"),
				tag(HOME_ASSISTANT_TAG, "Topics that only Home Assistant needs")));

		final var info = new LinkedHashMap<String, Object>();

		info.put("title", application);
		info.put("version", version);
		info.put("description", DESCRIPTION);
		info.put("tags", tags.toList());

		return info;
	}

	/**
	 * Lists all topics of the application - first the topics of each device, then the common ones.
	 *
	 * @param devices the views of all devices
	 * @return Topics in the order of the document
	 */
	private Stream<AsyncApiTopic> topics(final List<DeviceView> devices) {

		final var ofDevices = devices
			.stream()
			.flatMap(this::topicsOf);
		final var common = Stream.of(
			availability(),
			discovery(),
			homeAssistantStatus());

		return Stream.concat(ofDevices, common);
	}

	/**
	 * Lists the topics of one device - first the topics of each entity, then the event and the
	 * availability.
	 *
	 * @param device the view of the device
	 * @return Topics of the device
	 */
	private Stream<AsyncApiTopic> topicsOf(final DeviceView device) {

		final var ofEntities = device
			.entities()
			.stream()
			.flatMap(entity -> topicsOf(device, entity));
		final var ofDevice = Stream.of(rejectedCommand(device), availability(device));

		return Stream.concat(ofEntities, ofDevice);
	}

	/**
	 * Lists the topics of one entity. A read-only entity has only the state.
	 *
	 * @param device the view of the device
	 * @param entity the view of the entity
	 * @return Topics of the entity
	 */
	private Stream<AsyncApiTopic> topicsOf(final DeviceView device, final EntityView entity) {

		final var state = state(device, entity);
		final var isWritable = entity.writable();

		if (!isWritable) {
			return Stream.of(state);
		}

		final var command = command(device, entity);

		return Stream.of(state, command);
	}

	/**
	 * Describes the state topic of an entity.
	 *
	 * @param device the view of the device
	 * @param entity the view of the entity
	 * @return State topic
	 */
	private AsyncApiTopic state(final DeviceView device, final EntityView entity) {

		final var address = new EntityAddress(device.id(), entity.id());
		final var id = id(device.id(), entity.id(), "state");
		final var hasRange = entity.min() != null;
		final var description = hasRange ? NUMBER_STATE_DESCRIPTION : STATE_DESCRIPTION;

		return AsyncApiTopic
			.builder()
			.id(id)
			.title(entity.name() + " - state")
			.description(description)
			.address(topics.state(address))
			.sendRetained()
			.tag(device.id())
			.payload(ValueSchema.ofState(entity))
			.build();
	}

	/**
	 * Describes the command topic of an entity.
	 *
	 * @param device the view of the device
	 * @param entity the view of the entity
	 * @return Command topic
	 */
	private AsyncApiTopic command(final DeviceView device, final EntityView entity) {

		final var address = new EntityAddress(device.id(), entity.id());
		final var id = id(device.id(), entity.id(), "set");

		return AsyncApiTopic
			.builder()
			.id(id)
			.title(entity.name() + " - command")
			.description(COMMAND_DESCRIPTION)
			.address(topics.command(address))
			.receive()
			.tag(device.id())
			.payload(ValueSchema.ofCommand(entity))
			.build();
	}

	/**
	 * Describes the topic of the rejected command events of a device.
	 *
	 * @param device the view of the device
	 * @return Event topic
	 */
	private AsyncApiTopic rejectedCommand(final DeviceView device) {

		final var id = id(device.id(), RejectedCommands.EVENT_ID, "event");

		return AsyncApiTopic
			.builder()
			.id(id)
			.title(RejectedCommands.NAME)
			.description(REJECTED_DESCRIPTION)
			.address(topics.event(device.id(), RejectedCommands.EVENT_ID))
			.send()
			.tag(device.id())
			.payload(rejectedCommandSchema())
			.build();
	}

	/**
	 * Describes the availability topic of the application.
	 *
	 * @return Availability topic
	 */
	private AsyncApiTopic availability() {
		return AsyncApiTopic
			.builder()
			.id("availability")
			.title("Availability")
			.description(AVAILABILITY_DESCRIPTION)
			.address(topics.availability())
			.sendRetained()
			.tag(APPLICATION_TAG)
			.payload(oneOf(ONLINE_MSG, OFFLINE_MSG))
			.build();
	}

	/**
	 * Describes the availability topic of a device.
	 *
	 * @param device the view of the device
	 * @return Availability topic
	 */
	private AsyncApiTopic availability(final DeviceView device) {
		return AsyncApiTopic
			.builder()
			.id(id(device.id(), "availability"))
			.title(device.name() + " - availability")
			.description(DEVICE_AVAILABILITY_DESCRIPTION)
			.address(topics.availability(device.id()))
			.sendRetained()
			.tag(device.id())
			.payload(oneOf(ONLINE_MSG, OFFLINE_MSG))
			.build();
	}

	/**
	 * Describes all discovery topics as one, with parameters. Only Home Assistant reads them, and
	 * one channel for each entity would make the document almost twice as long.
	 *
	 * @return Discovery topic
	 */
	private AsyncApiTopic discovery() {
		return AsyncApiTopic
			.builder()
			.id("discovery")
			.title("Home Assistant discovery")
			.description(DISCOVERY_DESCRIPTION)
			.address(topics.discovery("{component}", "{device}", "{entity}"))
			.parameters(DISCOVERY_PARAMETERS)
			.sendRetained()
			.tag(HOME_ASSISTANT_TAG)
			.payload(Map.of("type", "object"))
			.build();
	}

	/**
	 * Describes the status topic of Home Assistant.
	 *
	 * @return Status topic
	 */
	private AsyncApiTopic homeAssistantStatus() {
		return AsyncApiTopic
			.builder()
			.id("homeAssistantStatus")
			.title("Home Assistant status")
			.description(STATUS_DESCRIPTION)
			.address(topics.status())
			.receive()
			.tag(HOME_ASSISTANT_TAG)
			.payload(oneOf(ONLINE_MSG, OFFLINE_MSG))
			.build();
	}

	/**
	 * Describes the payload of the rejected command event, {@link RejectedCommands.Payload}. A test
	 * compares this schema with a real event, so they cannot become different.
	 *
	 * @return JSON Schema of the event
	 */
	private static Map<String, Object> rejectedCommandSchema() {

		final var properties = new LinkedHashMap<String, Object>();

		properties.put("event_type", oneOf(RejectedCommands.EVENT_TYPE));
		properties.put("entity", text("Identifier of the entity the command was for"));
		properties.put("value", textOrNull("The rejected value, null when the command had none"));
		properties.put("source", text("Where the command came from, for example mqtt"));
		properties.put("reason", text("Why the command was rejected"));

		final var schema = new LinkedHashMap<String, Object>();

		schema.put("type", "object");
		schema.put("properties", properties);
		schema.put("required", List.copyOf(properties.keySet()));
		schema.put("additionalProperties", false);

		return schema;
	}

	/**
	 * Makes the schema of a free text.
	 *
	 * @param description what the text is
	 * @return JSON Schema
	 */
	private static Map<String, Object> text(final String description) {

		final var schema = new LinkedHashMap<String, Object>();

		schema.put("type", STRING);
		schema.put("description", description);

		return schema;
	}

	/**
	 * Makes the schema of a free text that can be missing.
	 *
	 * @param description what the text is
	 * @return JSON Schema
	 */
	private static Map<String, Object> textOrNull(final String description) {

		final var schema = text(description);

		schema.put("type", List.of(STRING, "null"));

		return schema;
	}

	/**
	 * Makes the schema of a text that is one of the given values.
	 *
	 * @param values the possible values
	 * @return JSON Schema
	 */
	private static Map<String, Object> oneOf(final String... values) {

		final var schema = new LinkedHashMap<String, Object>();

		schema.put("type", STRING);
		schema.put("enum", List.of(values));

		return schema;
	}

	/**
	 * Makes a group of topics.
	 *
	 * @param name the name of the group, topics refer to it
	 * @param description the description for the reader
	 * @return Tag
	 */
	private static Map<String, Object> tag(final String name, final String description) {

		final var tag = new LinkedHashMap<String, Object>();

		tag.put("name", name);
		tag.put("description", description);

		return tag;
	}

	/**
	 * Describes the parameters of the discovery topic, in the order of the topic levels.
	 *
	 * @return Descriptions by parameter name
	 */
	private static Map<String, String> discoveryParameters() {

		final var parameters = new LinkedHashMap<String, String>();

		parameters.put("component", "Home Assistant component, for example switch");
		parameters.put("device", "Device identifier");
		parameters.put("entity", "Entity identifier");

		return parameters;
	}

	/**
	 * Joins the parts of a topic identifier with dots. The identifiers of devices and entities have
	 * no dots, so two topics never get the same one.
	 *
	 * @param parts the device, the entity and the kind of the topic
	 * @return Identifier, for example {@code heater.power.state}
	 */
	private static String id(final String... parts) {
		return String.join(".", parts);
	}
}
