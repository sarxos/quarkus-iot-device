package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.api.BinarySensorDeviceClass.RUNNING;
import static com.github.sarxos.ha.api.NumericMode.SLIDER;
import static com.github.sarxos.ha.api.SensorDeviceClass.TEMPERATURE;
import static com.github.sarxos.ha.api.StateClass.MEASUREMENT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.runtime.DeviceModel;
import com.github.sarxos.ha.runtime.EntityKind;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * The extension describes devices and entities at build time. The runtime gets the descriptors
 * through the recorder, as the synthetic {@link DeviceModel} bean.
 */
class DeviceModelTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Heater.class));

	@Inject
	DeviceModel model;

	@Test
	void test_describesDevice() {

		final var device = model
			.entity(Heater.class, "temperature")
			.device();

		assertEquals("boiler", device.id());
		assertEquals("Heater", device.name());
		assertEquals("DIY", device.manufacturer());
		assertEquals("", device.model());
		assertSame(Heater.class, device.beanClass());
	}

	@Test
	void test_describesSensor() {

		final var sensor = model.entity(Heater.class, "temperature");

		assertEquals("Temperature", sensor.name());
		assertEquals(EntityKind.SENSOR, sensor.kind());
		assertEquals(Double.class, sensor.valueType());
		assertEquals("°C", sensor.unit());
		assertEquals("temperature", sensor.deviceClass());
		assertEquals("measurement", sensor.stateClass());
	}

	@Test
	void test_describesBinarySensor() {

		final var heating = model.entity(Heater.class, "heating");

		assertEquals(EntityKind.BINARY_SENSOR, heating.kind());
		assertEquals(Boolean.class, heating.valueType());
		assertEquals("running", heating.deviceClass());
		assertNull(heating.unit());
	}

	@Test
	void test_describesSwitch() {

		final var enabled = model.entity(Heater.class, "enabled");

		assertEquals(EntityKind.SWITCH, enabled.kind());
		assertNull(enabled.deviceClass());
	}

	@Test
	void test_describesNumber() {

		final var target = model.entity(Heater.class, "target_temperature");

		assertEquals(EntityKind.NUMERIC, target.kind());
		assertEquals(Integer.class, target.valueType());
		assertEquals(5.0, target.min());
		assertEquals(30.0, target.max());
		assertEquals(0.5, target.step());
		assertEquals("slider", target.mode());
		assertEquals(21.0, target.initial());
	}

	@Singleton
	@HaDevice(
		id = "boiler",
		name = "Heater",
		manufacturer = "DIY")
	static class Heater {

		@Sensor(
			name = "Temperature",
			unit = "°C",
			deviceClass = TEMPERATURE,
			stateClass = MEASUREMENT)
		State<Double> temperature;

		@BinarySensor(
			name = "Heating",
			deviceClass = RUNNING)
		State<Boolean> heating;

		@Switch(name = "Enabled")
		State<Boolean> enabled;

		@Numeric(
			name = "Target temperature",
			unit = "°C",
			min = 5,
			max = 30,
			step = 0.5,
			mode = SLIDER,
			initial = 21)
		State<Integer> targetTemperature;
	}
}
