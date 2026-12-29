package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.deployment.RetainedStates.publishedTo;
import static org.assertj.core.api.Assertions.assertThat;

import org.eclipse.microprofile.reactive.messaging.spi.Connector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.BinarySensorDeviceClass;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.NumericDeviceClass;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.SensorDeviceClass;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.StateClass;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.api.SwitchDeviceClass;

import io.quarkus.test.QuarkusExtensionTest;
import io.smallrye.reactive.messaging.memory.TestingConnector;
import jakarta.inject.Inject;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;


/**
 * The device class from an entity annotation goes to the discovery config, for every kind of entity
 * that has this attribute, under the identifier that Home Assistant knows.
 */
class DeviceClassDiscoveryTest {

	/**
	 * Microamperes with the micro sign, as most keyboards type it.
	 */
	private static final String MICROAMPERE_WITH_MICRO_SIGN = "\u00B5A";

	/**
	 * Microamperes with the Greek letter mu, the only form that Home Assistant accepts.
	 */
	private static final String MICROAMPERE_WITH_GREEK_MU = "\u03BCA";

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Garage.class, RetainedStates.class));

	/**
	 * Device with an entity of each kind that can have a device class, and one entity of each kind
	 * without it.
	 */
	@HaDevice(name = "Garage")
	static class Garage {

		/**
		 * Concentration of carbon dioxide.
		 */
		@Sensor(
			name = "Air",
			unit = "ppm",
			deviceClass = SensorDeviceClass.CARBON_DIOXIDE)
		State<Integer> air;

		/**
		 * Moment of the last opening, a sensor with a text.
		 */
		@Sensor(
			name = "Opened at",
			deviceClass = SensorDeviceClass.TIMESTAMP)
		State<String> openedAt;

		/**
		 * State of the door.
		 */
		@BinarySensor(
			name = "Door",
			deviceClass = BinarySensorDeviceClass.GARAGE_DOOR)
		State<Boolean> door;

		/**
		 * Power outlet for the charger.
		 */
		@Switch(
			name = "Charger",
			deviceClass = SwitchDeviceClass.OUTLET)
		State<Boolean> charger;

		/**
		 * Time after which the door closes itself.
		 */
		@Numeric(
			name = "Close after",
			unit = "min",
			deviceClass = NumericDeviceClass.DURATION)
		State<Integer> closeAfter;

		/**
		 * Current of the door sensor, with a unit that Home Assistant refuses with the micro sign.
		 */
		@Sensor(
			name = "Standby current",
			unit = MICROAMPERE_WITH_MICRO_SIGN,
			deviceClass = SensorDeviceClass.CURRENT)
		State<Double> standbyCurrent;

		/**
		 * Direction of the wind outside, with the state class of an angle.
		 */
		@Sensor(
			name = "Wind",
			unit = "°",
			deviceClass = SensorDeviceClass.WIND_DIRECTION,
			stateClass = StateClass.MEASUREMENT_ANGLE)
		State<Double> wind;

		/**
		 * Number of cars, a sensor without a device class.
		 */
		@Sensor(name = "Cars")
		State<Integer> cars;

		/**
		 * A binary sensor without a device class.
		 */
		@BinarySensor(name = "Clean")
		State<Boolean> clean;

		/**
		 * A switch without a device class.
		 */
		@Switch(name = "Radio")
		State<Boolean> radio;

		/**
		 * A number without a device class.
		 */
		@Numeric(name = "Volume")
		State<Integer> volume;
	}

	@Inject
	@Connector(TestingConnector.CONNECTOR)
	TestingConnector mqtt;

	@Inject
	ObjectMapper mapper;

	@ParameterizedTest
	@CsvSource({
		"sensor,        air,         carbon_dioxide",
		"sensor,        opened_at,   timestamp",
		"binary_sensor, door,        garage_door",
		"switch,        charger,     outlet",
		"number,        close_after, duration"
	})
	void test_announcesDeviceClass(final String component, final String entityId, final String expected) {

		final var config = config(component, entityId);

		assertThat(config.path("device_class").stringValue()).isEqualTo(expected);
	}

	@ParameterizedTest
	@CsvSource({
		"sensor,        cars",
		"binary_sensor, clean",
		"switch,        radio",
		"number,        volume"
	})
	void test_announcesNoDeviceClassWhenNotDeclared(final String component, final String entityId) {

		final var config = config(component, entityId);

		assertThat(config.has("device_class")).isFalse();
	}

	/**
	 * Home Assistant refuses microamperes with the micro sign, so the config must have the Greek
	 * letter.
	 */
	@Test
	void test_announcesMicroUnitWithGreekMu() {

		final var config = config("sensor", "standby_current");

		assertThat(config.path("unit_of_measurement").stringValue()).isEqualTo(MICROAMPERE_WITH_GREEK_MU);
	}

	@Test
	void test_announcesStateClassOfAngle() {

		final var config = config("sensor", "wind");

		assertThat(config.path("device_class").stringValue()).isEqualTo("wind_direction");
		assertThat(config.path("state_class").stringValue()).isEqualTo("measurement_angle");
	}

	/**
	 * Returns the discovery config the application published at start.
	 *
	 * @param component the Home Assistant component, for example {@code sensor}
	 * @param entityId the entity identifier
	 * @return Config sent to Home Assistant
	 */
	private JsonNode config(final String component, final String entityId) {

		final var topic = String.join("/", "homeassistant", component, "garage", entityId, "config");
		final var payloads = publishedTo(mqtt, topic);

		assertThat(payloads).isNotEmpty();

		return mapper.readTree(payloads.getFirst());
	}
}
