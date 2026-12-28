package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.api.BinarySensorDeviceClass.RUNNING;
import static com.github.sarxos.ha.deployment.RetainedStates.publishedTo;
import static org.assertj.core.api.Assertions.assertThat;

import org.eclipse.microprofile.reactive.messaging.spi.Connector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;

import io.quarkus.test.QuarkusExtensionTest;
import io.smallrye.reactive.messaging.memory.TestingConnector;
import jakarta.inject.Inject;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;


/**
 * The icon from an entity annotation goes to the discovery config, for every kind of entity that
 * has this attribute. An entity without an icon has no {@code icon} in its config, so Home
 * Assistant picks the icon itself.
 */
class EntityIconTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Computer.class, RetainedStates.class));

	/**
	 * Device with one entity of each kind that can have an icon, and a sensor without an icon.
	 */
	@HaDevice(name = "Computer")
	static class Computer {

		/**
		 * Free memory, a sensor with an icon.
		 */
		@Sensor(
			name = "Memory",
			icon = "mdi:memory")
		State<Long> memory;

		/**
		 * Fan state, a binary sensor with an icon that replaces the icon of its device class.
		 */
		@BinarySensor(
			name = "Fan",
			deviceClass = RUNNING,
			icon = "mdi:fan")
		State<Boolean> fan;

		/**
		 * Backlight, a switch with an icon.
		 */
		@Switch(
			name = "Backlight",
			icon = "mdi:keyboard")
		State<Boolean> backlight;

		/**
		 * Brightness, a number with an icon.
		 */
		@Numeric(
			name = "Brightness",
			icon = "mdi:brightness-6")
		State<Integer> brightness;

		/**
		 * Number of processes, a sensor without an icon.
		 */
		@Sensor(name = "Processes")
		State<Long> processes;
	}

	@Inject
	@Connector(TestingConnector.CONNECTOR)
	TestingConnector mqtt;

	@Inject
	ObjectMapper mapper;

	@ParameterizedTest
	@CsvSource({
		"sensor, memory, mdi:memory",
		"binary_sensor, fan, mdi:fan",
		"switch, backlight, mdi:keyboard",
		"number, brightness, mdi:brightness-6"
	})
	void test_announcesIcon(final String component, final String entityId, final String expected) {

		final var config = config(component, entityId);

		assertThat(config.path("icon").stringValue()).isEqualTo(expected);
	}

	@Test
	void test_announcesNoIconWhenNotDeclared() {

		final var config = config("sensor", "processes");

		assertThat(config.has("icon")).isFalse();
	}

	/**
	 * Returns the discovery config the application published at start.
	 *
	 * @param component the Home Assistant component, for example {@code sensor}
	 * @param entityId the entity identifier
	 * @return Config sent to Home Assistant
	 */
	private JsonNode config(final String component, final String entityId) {

		final var topic = String.join("/", "homeassistant", component, "computer", entityId, "config");
		final var payloads = publishedTo(mqtt, topic);

		assertThat(payloads).isNotEmpty();

		return mapper.readTree(payloads.getFirst());
	}
}
