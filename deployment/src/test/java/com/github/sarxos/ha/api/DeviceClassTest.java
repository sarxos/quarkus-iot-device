package com.github.sarxos.ha.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;


/**
 * The constants of device classes have the identifiers that Home Assistant expects.
 */
class DeviceClassTest {

	static Stream<Arguments> identifiers() {
		return Stream.of(
			Arguments.of(SensorDeviceClass.TEMPERATURE_DELTA, "temperature_delta"),
			Arguments.of(SensorDeviceClass.PM25, "pm25"),
			Arguments.of(SensorDeviceClass.CARBON_MONOXIDE, "carbon_monoxide"),
			Arguments.of(SensorDeviceClass.CARBON_DIOXIDE, "carbon_dioxide"),
			Arguments.of(BinarySensorDeviceClass.GARAGE_DOOR, "garage_door"),
			Arguments.of(BinarySensorDeviceClass.CARBON_MONOXIDE, "carbon_monoxide"),
			Arguments.of(SwitchDeviceClass.OUTLET, "outlet"),
			Arguments.of(NumericDeviceClass.CARBON_DIOXIDE, "carbon_dioxide"));
	}

	@ParameterizedTest
	@MethodSource("identifiers")
	void test_hasIdentifierOfHomeAssistant(final DeviceClass deviceClass, final String expected) {
		assertThat(deviceClass.id()).isEqualTo(expected);
	}

	@Test
	void test_hasNoIdentifierForNone() {
		assertThat(SensorDeviceClass.NONE.id()).isNull();
		assertThat(BinarySensorDeviceClass.NONE.id()).isNull();
		assertThat(SwitchDeviceClass.NONE.id()).isNull();
		assertThat(NumericDeviceClass.NONE.id()).isNull();
	}

	/**
	 * A number gets its units from the sensor class, so both must be the same class.
	 *
	 * @param numericClass the device class of a number
	 */
	@ParameterizedTest
	@EnumSource
	void test_numericClassHasSensorClassOfSameName(final NumericDeviceClass numericClass) {

		final var sensorClass = numericClass.sensorClass();

		assertThat(sensorClass.name()).isEqualTo(numericClass.name());
	}

	/**
	 * Every sensor class with a number has its class of a number, so none is forgotten after a
	 * refresh of the lists.
	 */
	@Test
	void test_everyNumericSensorClassHasNumericClass() {

		final var expected = Stream
			.of(SensorDeviceClass.values())
			.filter(SensorDeviceClass::isNumeric)
			.toList();

		assertThat(NumericDeviceClass.values())
			.filteredOn(numericClass -> numericClass != NumericDeviceClass.NONE)
			.extracting(NumericDeviceClass::sensorClass)
			.containsExactlyInAnyOrderElementsOf(expected);
	}
}
