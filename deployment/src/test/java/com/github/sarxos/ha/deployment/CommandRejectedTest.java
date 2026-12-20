package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.testdevice.TestGauge.ID;
import static com.github.sarxos.ha.deployment.testdevice.TestGauge.LEVEL;
import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.util.List;

import org.eclipse.microprofile.reactive.messaging.Message;
import org.eclipse.microprofile.reactive.messaging.spi.Connector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.testdevice.TestGauge;
import com.github.sarxos.ha.mqtt.MqttTransport;
import com.github.sarxos.ha.runtime.CommandResult;
import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.QuarkusExtensionTest;
import io.smallrye.reactive.messaging.memory.TestingConnector;
import jakarta.inject.Inject;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;


/**
 * Each device gets the event entity "Rejected command" in Home Assistant. A rejected command of
 * the device fires an event with the entity, the value, the source and the reason. The events
 * come for commands from all sources, also for an unknown entity of a known device. They are not
 * retained. A command for an unknown device fires nothing, because there is no device to show it
 * on.
 */
class CommandRejectedTest {

	private static final String CONFIG = "homeassistant/event/gauge/rejected_command/config";
	private static final String EVENTS = "home/gauge/rejected_command/event";

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root
			.addClasses(TestGauge.class, RetainedStates.class));

	@Inject
	@Connector(TestingConnector.CONNECTOR)
	TestingConnector mqtt;

	@Inject
	DeviceProbe<TestGauge> probe;

	@Inject
	ObjectMapper mapper;

	@Test
	void test_announcesRejectedCommandEntity() {

		final var configs = RetainedStates.sentTo(mqtt, CONFIG);

		assertThat(configs)
			.isNotEmpty()
			.allMatch(RetainedStates::isRetained);

		final var config = json(configs.getFirst());

		assertThat(config.path("name").stringValue()).isEqualTo("Rejected command");
		assertThat(config.path("unique_id").stringValue()).isEqualTo("gauge:rejected_command");
		assertThat(config.path("default_entity_id").stringValue()).isEqualTo("event.gauge_rejected_command");
		assertThat(config.path("state_topic").stringValue()).isEqualTo(EVENTS);
		assertThat(config.path("event_types").get(0).stringValue()).isEqualTo("rejected");
		assertThat(config.path("entity_category").stringValue()).isEqualTo("diagnostic");
		assertThat(config.path("device").path("identifiers").get(0).stringValue()).isEqualTo(ID);
	}

	@Test
	void test_firesEventForRejectedMqttCommand() {

		RetainedStates.deliverCommand(mqtt, ID, LEVEL, "150");

		final var event = awaitEvent("150");

		assertThat(event.path("event_type").stringValue()).isEqualTo("rejected");
		assertThat(event.path("entity").stringValue()).isEqualTo(LEVEL);
		assertThat(event.path("source").stringValue()).isEqualTo(MqttTransport.SOURCE);
		assertThat(event.path("reason").stringValue()).isNotBlank();
		assertThat(probe.<Double> get(LEVEL)).isEqualTo(10.0);
	}

	@Test
	void test_firesEventForCommandFromAnySource() {

		assertThat(probe.command(LEVEL, "-5")).isInstanceOf(CommandResult.Rejected.class);

		final var event = awaitEvent("-5");

		assertThat(event.path("source").stringValue()).isEqualTo(DeviceProbe.SOURCE);
	}

	@Test
	void test_firesEventForUnknownEntityOfKnownDevice() {

		RetainedStates.deliverCommand(mqtt, ID, "missing", "7");

		final var event = awaitEvent("7");

		assertThat(event.path("entity").stringValue()).isEqualTo("missing");
		assertThat(event.path("reason").stringValue()).contains("Unknown entity");
	}

	@Test
	void test_firesNothingForUnknownDevice() {

		RetainedStates.deliverCommand(mqtt, "nothing", LEVEL, "8");
		RetainedStates.deliverCommand(mqtt, ID, LEVEL, "151");

		// Commands go one by one, so when the second event is here, the first command is done.

		awaitEvent("151");

		assertThat(RetainedStates.publishedTo(mqtt, "home/nothing/rejected_command/event"))
			.isEmpty();
	}

	/**
	 * Waits for the event of the rejected value, and checks that it is not retained.
	 */
	private JsonNode awaitEvent(final String value) {

		final var events = await()
			.atMost(ofSeconds(5))
			.until(() -> eventsOf(value), found -> !found.isEmpty());

		assertThat(events)
			.singleElement()
			.matches(event -> !RetainedStates.isRetained(event));

		return json(events.getFirst());
	}

	private List<? extends Message<String>> eventsOf(final String value) {
		return RetainedStates
			.sentTo(mqtt, EVENTS)
			.stream()
			.filter(event -> value.equals(json(event).path("value").stringValue()))
			.toList();
	}

	private JsonNode json(final Message<String> message) {
		return mapper.readTree(message.getPayload());
	}
}
