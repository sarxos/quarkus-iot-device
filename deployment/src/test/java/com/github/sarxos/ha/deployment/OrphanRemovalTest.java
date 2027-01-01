package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.testdevice.TestBoiler.COMFORT;
import static com.github.sarxos.ha.deployment.testdevice.TestBoiler.ECO;
import static com.github.sarxos.ha.deployment.testdevice.TestBoiler.ID;
import static org.apache.commons.lang3.StringUtils.EMPTY;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Arrays;
import java.util.logging.Level;

import org.eclipse.microprofile.reactive.messaging.spi.Connector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.deployment.testdevice.TestBoiler;
import com.github.sarxos.ha.mqtt.MqttTransport;
import com.github.sarxos.ha.mqtt.Topics;
import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.QuarkusExtensionTest;
import io.smallrye.reactive.messaging.memory.TestingConnector;
import jakarta.inject.Inject;


/**
 * The broker keeps discovery configs of entities that are no longer in the code - an entity that
 * was removed, and the eco temperature that was a sensor before it became a number. When the
 * restore window ends, they are removed from Home Assistant with an empty config, and a warning
 * lists them. The state of the removed entity is cleared too, but the state of the eco
 * temperature is not, because the number still uses it. The configs of another application and
 * of the entities in the code are not touched, nor is the config of the rejected command entity,
 * which the transport adds to each device. The rejected command entity of a device that is no
 * longer in the code is removed. The same goes for the entity and the availability of such a device.
 * The config of this entity has a list of availability topics, and the others have one topic, like in
 * older versions. A config that is not JSON is ignored, and does not stop the collection.
 */
class OrphanRemovalTest {

	private static final Duration RESTORE_WINDOW = Duration.ofSeconds(3);

	private static final String SENSOR = "sensor";
	private static final String NUMBER = "number";
	private static final String REMOVED = "old_probe";
	private static final String FOREIGN = "foreign";
	private static final String BROKEN = "broken";
	private static final String EVENT = "event";
	private static final String REJECTED = "rejected_command";

	private static final String REMOVED_CONFIG = config(SENSOR, REMOVED);
	private static final String REMOVED_STATE = state(REMOVED);
	private static final String OLD_ECO_CONFIG = config(SENSOR, ECO);
	private static final String ECO_STATE = state(ECO);
	private static final String FOREIGN_CONFIG = config(SENSOR, FOREIGN);
	private static final String FOREIGN_STATE = state(FOREIGN);
	private static final String FOREIGN_AVAILABILITY = "home/other/availability";
	private static final String COMFORT_CONFIG = config(NUMBER, COMFORT);
	private static final String COMFORT_STATE = state(COMFORT);
	private static final String BROKEN_CONFIG = config(SENSOR, BROKEN);
	private static final String REJECTED_CONFIG = config(EVENT, REJECTED);
	private static final String REJECTED_EVENTS = "home/boiler/rejected_command/event";
	private static final String OLD_DEVICE = "old_device";
	private static final String OLD_REJECTED_CONFIG = config(EVENT, OLD_DEVICE, REJECTED);
	private static final String OLD_PUMP_CONFIG = config("switch", OLD_DEVICE, "pump");
	private static final String OLD_PUMP_STATE = "home/old_device/pump/state";
	private static final String OLD_REJECTED_EVENTS = "home/old_device/rejected_command/event";

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root
			.addClasses(TestBoiler.class, RetainedStates.class)
			.addAsResource(RetainedStates.RESTORE_CONFIG, RetainedStates.CONFIG_RESOURCE))
		.setLogRecordPredicate(record -> MqttTransport.class
			.getName()
			.equals(record.getLoggerName()))
		.assertLogRecords(records -> assertThat(records)
			.filteredOn(record -> Level.WARNING.equals(record.getLevel()))
			.singleElement()
			.extracting(record -> Arrays.toString(record.getParameters()))
			.asString()
			.contains(REMOVED_CONFIG, OLD_ECO_CONFIG, OLD_REJECTED_CONFIG, OLD_PUMP_CONFIG)
			.doesNotContain(FOREIGN_CONFIG, COMFORT_CONFIG, BROKEN_CONFIG, REJECTED_CONFIG));

	@Inject
	@Connector(TestingConnector.CONNECTOR)
	TestingConnector mqtt;

	@Inject
	DeviceProbe<TestBoiler> probe;

	@Inject
	Topics topics;

	@Test
	void test_removesEntitiesThatAreNoLongerInCode() {

		final var availability = topics.availability();
		final var foreign = payload(FOREIGN_AVAILABILITY, FOREIGN_STATE);

		RetainedStates.deliverConfig(mqtt, REMOVED_CONFIG, payload(availability, REMOVED_STATE));
		RetainedStates.deliverConfig(mqtt, OLD_ECO_CONFIG, payload(availability, ECO_STATE));
		RetainedStates.deliverConfig(mqtt, FOREIGN_CONFIG, foreign);
		RetainedStates.deliverConfig(mqtt, COMFORT_CONFIG, payload(availability, COMFORT_STATE));
		RetainedStates.deliverConfig(mqtt, REJECTED_CONFIG, payload(availability, REJECTED_EVENTS));
		RetainedStates.deliverConfig(mqtt, OLD_REJECTED_CONFIG,
			payload(availability, OLD_REJECTED_EVENTS));

		RetainedStates.deliverConfig(mqtt, OLD_PUMP_CONFIG, """
			{
			  "availability": [{"topic": "%s"}, {"topic": "%s"}],
			  "state_topic": "%s"
			}""".formatted(availability, topics.availability(OLD_DEVICE), OLD_PUMP_STATE));

		// A failure to parse would not acknowledge the message, and the delivery would time out.

		RetainedStates.deliverConfig(mqtt, BROKEN_CONFIG, "not JSON");

		// Nothing is removed before the restore window ends.

		probe.advance(RESTORE_WINDOW.minusSeconds(1));

		assertThat(RetainedStates.publishedTo(mqtt, REMOVED_CONFIG)).isEmpty();

		probe.advance(Duration.ofSeconds(1));

		assertThat(RetainedStates.publishedTo(mqtt, REMOVED_CONFIG)).containsExactly(EMPTY);
		assertThat(RetainedStates.publishedTo(mqtt, REMOVED_STATE)).containsExactly(EMPTY);
		assertThat(RetainedStates.publishedTo(mqtt, OLD_ECO_CONFIG)).containsExactly(EMPTY);
		assertThat(RetainedStates.published(mqtt, ID, ECO)).doesNotContain(EMPTY);
		assertThat(RetainedStates.publishedTo(mqtt, FOREIGN_CONFIG)).isEmpty();
		assertThat(RetainedStates.publishedTo(mqtt, FOREIGN_STATE)).isEmpty();
		assertThat(RetainedStates.publishedTo(mqtt, COMFORT_CONFIG)).doesNotContain(EMPTY);
		assertThat(RetainedStates.publishedTo(mqtt, BROKEN_CONFIG)).isEmpty();
		assertThat(RetainedStates.publishedTo(mqtt, REJECTED_CONFIG)).doesNotContain(EMPTY);
		assertThat(RetainedStates.publishedTo(mqtt, REJECTED_EVENTS)).isEmpty();
		assertThat(RetainedStates.publishedTo(mqtt, OLD_REJECTED_CONFIG)).containsExactly(EMPTY);
		assertThat(RetainedStates.publishedTo(mqtt, OLD_PUMP_CONFIG)).containsExactly(EMPTY);
		assertThat(RetainedStates.publishedTo(mqtt, OLD_PUMP_STATE)).containsExactly(EMPTY);
		assertThat(RetainedStates.publishedTo(mqtt, topics.availability(OLD_DEVICE))).containsExactly(EMPTY);
		assertThat(RetainedStates.publishedTo(mqtt, topics.availability(ID))).doesNotContain(EMPTY);
	}

	private static String config(final String component, final String entityId) {
		return config(component, ID, entityId);
	}

	private static String config(
		final String component,
		final String deviceId,
		final String entityId) {

		return String.join("/", "homeassistant", component, deviceId, entityId, "config");
	}

	private static String state(final String entityId) {
		return String.join("/", "home", ID, entityId, "state");
	}

	private static String payload(final String availability, final String state) {
		return """
			{"availability_topic": "%s", "state_topic": "%s"}""".formatted(availability, state);
	}
}
