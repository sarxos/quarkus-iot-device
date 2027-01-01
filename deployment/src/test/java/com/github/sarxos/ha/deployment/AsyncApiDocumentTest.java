package com.github.sarxos.ha.deployment;

import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.List;
import java.util.regex.Pattern;

import org.eclipse.microprofile.reactive.messaging.Message;
import org.eclipse.microprofile.reactive.messaging.spi.Connector;
import org.jboss.shrinkwrap.api.asset.StringAsset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.Computing;
import com.github.sarxos.ha.api.Entity;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Reducer;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.deployment.testutils.JsonSchema;
import com.github.sarxos.ha.runtime.CommandResult;
import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.QuarkusExtensionTest;
import io.quarkus.test.common.http.TestHTTPResource;
import io.smallrye.reactive.messaging.memory.TestingConnector;
import io.smallrye.reactive.messaging.mqtt.SendingMqttMessageMetadata;
import jakarta.inject.Inject;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;


/**
 * The AsyncAPI document is valid, uses the configured topics and tells the truth - about the
 * messages that the application really sends, and about the commands that it really accepts.
 */
class AsyncApiDocumentTest {

	private static final String CONFIG = """
		quarkus.application.name = garden
		quarkus.iot-device.mqtt.root = yard
		quarkus.iot-device.home-assistant.discovery-prefix = discovery
		""";

	/**
	 * Parameter of an address, for example {@code {device}}.
	 */
	private static final Pattern PARAMETER = Pattern.compile("\\{[^}]+}");

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root
			.addClasses(
				Station.class,
				Phase.class,
				Phase.Idle.class,
				Phase.Working.class,
				Application.class,
				RetainedStates.class,
				JsonSchema.class)
			.addAsResource(new StringAsset(CONFIG), "application.properties"));

	/**
	 * Device with an entity of every kind and of every value type.
	 */
	@HaDevice(
		id = "station",
		name = "Pump station")
	static class Station {

		/**
		 * Power, a switch.
		 */
		@Switch(name = "Power")
		State<Boolean> power;

		/**
		 * Level, a number with a fraction.
		 */
		@Numeric(
			name = "Level",
			unit = "%",
			min = -10,
			max = 100,
			step = 0.5,
			initial = 50)
		State<Double> level;

		/**
		 * Number of cycles, a whole number.
		 */
		@Numeric(
			name = "Cycles",
			min = 1,
			max = 10,
			initial = 3)
		State<Integer> cycles;

		/**
		 * Whether the pump leaks, always off in this test.
		 */
		@BinarySensor(name = "Leak")
		State<Boolean> leak;

		/**
		 * Level in litres, computed from the level in percent.
		 *
		 * @return Litres
		 */
		@Computing
		@Sensor(
			name = "Volume",
			unit = "L")
		double volume() {
			return level.get() * 2.5;
		}

		/**
		 * Number of cycles in a year.
		 *
		 * @return Cycles
		 */
		@Computing
		@Sensor(name = "Year")
		long year() {
			return cycles.get() * 365L;
		}

		/**
		 * Mode as text.
		 *
		 * @return Text with a quote, which JSON must escape
		 */
		@Computing
		@Sensor(name = "Mode")
		String mode() {
			return "\"auto\" x" + cycles.get();
		}

		/**
		 * Pressure. Nothing sets it, so it has no value and the application sends no state.
		 */
		@Sensor(name = "Pressure")
		State<Double> pressure;

		/**
		 * Works while the power is ON.
		 *
		 * @param phase the current state
		 * @param power the power
		 * @param now the time of the step
		 * @return The next state
		 */
		@Reducer(
			name = "Phase",
			initial = Phase.Idle.class)
		Phase phase(final Phase phase, @Entity("power") final boolean power, final Instant now) {
			return switch (phase) {
				case Phase.Idle _ when power -> new Phase.Working(now);
				case Phase.Working _ when !power -> new Phase.Idle();
				default -> phase;
			};
		}
	}

	/**
	 * State of the reducer of the station.
	 */
	sealed interface Phase {

		/**
		 * The station waits.
		 */
		record Idle() implements Phase {}

		/**
		 * The station works.
		 *
		 * @param since the time of the start
		 */
		record Working(Instant since) implements Phase {}
	}

	/**
	 * Device with an identifier that is easy to confuse with the application itself.
	 */
	@HaDevice(
		id = "application",
		name = "Application")
	static class Application {

		/**
		 * Whether it is busy, always off in this test.
		 */
		@BinarySensor(name = "Busy")
		State<Boolean> busy;
	}

	@TestHTTPResource("/q/ha/asyncapi.json")
	URI address;

	@Inject
	@Connector(TestingConnector.CONNECTOR)
	TestingConnector mqtt;

	@Inject
	DeviceProbe<Station> probe;

	@Inject
	ObjectMapper mapper;

	@Test
	void test_isValidAsyncApi() throws Exception {

		final var response = get();

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.headers().firstValue("Content-Type")).contains("application/json");
		assertThat(JsonSchema.errorsOfAsyncApi(response.body())).isEmpty();
	}

	/**
	 * The check above is worth something only when the schema finds errors, also in the bindings.
	 */
	@ParameterizedTest
	@CsvSource(
		quoteCharacter = '`',
		value = {
			"\"action\" : \"send\", \"action\" : \"publish\"",
			"\"qos\" : 1,           \"qos\" : 7"
		})
	void test_schemaRefusesBrokenDocument(final String valid, final String invalid) throws Exception {

		final var broken = get()
			.body()
			.replace(valid, invalid);

		assertThat(JsonSchema.errorsOfAsyncApi(broken)).isNotEmpty();
	}

	@Test
	void test_usesConfiguredTopics() throws Exception {

		final var document = document();

		assertThat(document.at("/info/title").stringValue()).isEqualTo("garden");
		assertThat(addressOf(document, "station.power.state")).isEqualTo("yard/station/power/state");
		assertThat(addressOf(document, "station.power.set")).isEqualTo("yard/station/power/set");
		assertThat(addressOf(document, "station.rejected_command.event")).isEqualTo("yard/station/rejected_command/event");
		assertThat(addressOf(document, "availability")).isEqualTo("yard/garden/availability");
		assertThat(addressOf(document, "station.availability")).isEqualTo("yard/garden/station/availability");
		assertThat(addressOf(document, "discovery")).isEqualTo("discovery/{component}/{device}/{entity}/config");
		assertThat(addressOf(document, "homeAssistantStatus")).isEqualTo("discovery/status");
	}

	@Test
	void test_hasCommandTopicsOnlyOfWritableEntities() throws Exception {

		final var channels = document().path("channels");
		final var commands = channels
			.propertyNames()
			.stream()
			.filter(id -> id.endsWith(".set"));

		assertThat(commands).containsExactlyInAnyOrder(
			"station.power.set",
			"station.level.set",
			"station.cycles.set");
	}

	@Test
	void test_onlyNumberStateTellsAboutRangeOfCommands() throws Exception {

		final var operations = document().path("operations");
		final var level = operations.at("/station.level.state/description");
		final var power = operations.at("/station.power.state/description");
		final var volume = operations.at("/station.volume.state/description");

		assertThat(level.stringValue()).contains("at once. The range of commands");
		assertThat(power.stringValue()).doesNotContain("range");
		assertThat(volume.stringValue()).doesNotContain("range");
	}

	@Test
	void test_describesStateOfReducer() throws Exception {

		final var message = messageOf(document(), "station.phase.state");

		assertThat(message.path("contentType").stringValue()).isEqualTo("application/json");
		assertThat(errors(message, "{\"state\":\"Idle\",\"attributes\":{}}")).isEmpty();
		assertThat(errors(message, "{\"state\":\"Broken\",\"attributes\":{}}")).isNotEmpty();
		assertThat(errors(message, "{\"state\":\"Idle\"}")).isNotEmpty();
	}

	@Test
	void test_describesEntityWithoutValue() throws Exception {

		final var address = addressOf(document(), "station.pressure.state");

		assertThat(address).isEqualTo("yard/station/pressure/state");
		assertThat(RetainedStates.publishedTo(mqtt, address)).isEmpty();
	}

	@Test
	void test_everyGroupOfTopicsHasItsOwnName() throws Exception {

		final var names = document()
			.at("/info/tags")
			.values()
			.stream()
			.map(tag -> tag
				.path("name")
				.stringValue());

		assertThat(names)
			.contains("station", "application")
			.doesNotHaveDuplicates();
	}

	@Test
	void test_everyOperationRefersToExistingChannel() throws Exception {

		final var document = document();
		final var operations = document
			.path("operations")
			.values();

		assertThat(operations)
			.isNotEmpty()
			.allSatisfy(operation -> {

				final var ref = operation
					.at("/channel/$ref")
					.stringValue();
				final var pointer = ref.substring(1);

				assertThat(document.at(pointer).isObject())
					.as("Channel %s", ref)
					.isTrue();
			});
	}

	/**
	 * Every message that the application sent goes to a topic from the document, is retained when
	 * the document says so, and has a payload that the schema accepts. Among them are a value that
	 * the device set outside the range of commands, and a rejected command without a value.
	 */
	@Test
	void test_describesEverySentMessage() throws Exception {

		probe.command("power", "ON");
		probe.command("level", "42.5");
		probe.command("level", "500");
		probe.command("level", null);
		probe.set("level", 120.0);

		// A change goes out on another thread, so wait until this one is there.

		await()
			.atMost(ofSeconds(5))
			.untilAsserted(() -> assertThat(RetainedStates.publishedTo(mqtt, "yard/station/level/state")).contains("120"));

		assertThat(RetainedStates.publishedTo(mqtt, "yard/station/rejected_command/event"))
			.anyMatch(event -> event.contains("\"value\":null"));

		final var document = document();
		final var messages = mqtt
			.<String> outgoing("ha-out")
			.sent();

		assertThat(messages)
			.extracting(AsyncApiDocumentTest::topicOf)
			.contains(
				"yard/station/power/state",
				"yard/station/mode/state",
				"yard/station/phase/state",
				"yard/station/rejected_command/event",
				"yard/garden/availability",
				"yard/garden/station/availability",
				"discovery/switch/station/power/config");

		assertThat(messages).allSatisfy(message -> assertDescribed(document, message));
	}

	/**
	 * The schema and the application agree on commands, also at the limits of the range.
	 */
	@ParameterizedTest
	@CsvSource({
		"power,  ON,    true",
		"power,  OFF,   true",
		"power,  blue,  false",
		"level,  -10,   true",
		"level,  100,   true",
		"level,  0.25,  true",
		"level,  -10.1, false",
		"level,  100.1, false",
		"level,  true,  false",
		"cycles, 1,     true",
		"cycles, 10,    true",
		"cycles, 0,     false",
		"cycles, 11,    false",
		"cycles, 2.5,   false"
	})
	void test_acceptsSameCommandsAsApplication(
		final String entity,
		final String value,
		final boolean isValid) throws Exception {

		final var message = messageOf(document(), "station." + entity + ".set");
		final var errors = errors(message, value);
		final var result = probe.command(entity, value);

		assertThat(errors.isEmpty())
			.as("Schema errors %s", errors)
			.isEqualTo(isValid);
		assertThat(result instanceof CommandResult.Accepted)
			.as("Result of the command %s", result)
			.isEqualTo(isValid);
	}

	/**
	 * Checks one sent message against the only operation with its topic.
	 */
	private void assertDescribed(final JsonNode document, final Message<String> message) {

		final var topic = topicOf(message);
		final var ids = document
			.path("channels")
			.propertyNames()
			.stream()
			.filter(id -> matches(addressOf(document, id), topic))
			.toList();

		assertThat(ids)
			.as("Channels of %s", topic)
			.hasSize(1);

		final var id = ids.getFirst();
		final var operation = document
			.path("operations")
			.path(id);
		final var isRetained = operation
			.at("/bindings/mqtt/retain")
			.booleanValue();
		final var errors = errors(messageOf(document, id), message.getPayload());

		assertThat(operation.path("action").stringValue()).isEqualTo("send");
		assertThat(RetainedStates.isRetained(message))
			.as("Retained message to %s", topic)
			.isEqualTo(isRetained);
		assertThat(errors)
			.as("Payload of %s", topic)
			.isEmpty();
	}

	/**
	 * Checks a payload against the schema of a message. A plain text becomes a JSON string first,
	 * because the validator takes only JSON.
	 */
	private List<String> errors(final JsonNode message, final String payload) {

		final var contentType = message
			.path("contentType")
			.stringValue();
		final var isText = "text/plain".equals(contentType);
		final var json = isText ? mapper.writeValueAsString(payload) : payload;
		final var schema = message
			.path("payload")
			.toString();

		return JsonSchema.errors(schema, json);
	}

	private static boolean matches(final String address, final String topic) {

		final var regex = PARAMETER
			.matcher(address)
			.replaceAll("[^/]+");

		return topic.matches(regex);
	}

	private static String addressOf(final JsonNode document, final String id) {
		return document
			.path("channels")
			.path(id)
			.path("address")
			.stringValue();
	}

	private static JsonNode messageOf(final JsonNode document, final String id) {
		return document
			.path("channels")
			.path(id)
			.at("/messages/message");
	}

	private static String topicOf(final Message<?> message) {
		return message
			.getMetadata(SendingMqttMessageMetadata.class)
			.orElseThrow()
			.getTopic();
	}

	private JsonNode document() throws Exception {
		return mapper.readTree(get().body());
	}

	private HttpResponse<String> get() throws Exception {
		try (final var client = HttpClient.newHttpClient()) {

			final var request = HttpRequest
				.newBuilder(address)
				.build();

			return client.send(request, BodyHandlers.ofString());
		}
	}
}
