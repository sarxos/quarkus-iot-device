package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.api.BinarySensorDeviceClass.RUNNING;
import static com.github.sarxos.ha.api.NumericMode.SLIDER;
import static com.github.sarxos.ha.api.SensorDeviceClass.TEMPERATURE;
import static com.github.sarxos.ha.api.StateClass.MEASUREMENT;
import static org.assertj.core.api.Assertions.assertThat;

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

		assertThat(device.id()).isEqualTo("boiler");
		assertThat(device.name()).isEqualTo("Heater");
		assertThat(device.manufacturer()).isEqualTo("DIY");
		assertThat(device.model()).isEmpty();
		assertThat(device.beanClass()).isSameAs(Heater.class);
	}

	@Test
	void test_describesSensor() {

		final var sensor = model.entity(Heater.class, "temperature");

		assertThat(sensor.name()).isEqualTo("Temperature");
		assertThat(sensor.kind()).isEqualTo(EntityKind.SENSOR);
		assertThat(sensor.valueType()).isEqualTo(Double.class);
		assertThat(sensor.unit()).isEqualTo("°C");
		assertThat(sensor.deviceClass()).isEqualTo("temperature");
		assertThat(sensor.stateClass()).isEqualTo("measurement");
	}

	@Test
	void test_describesBinarySensor() {

		final var heating = model.entity(Heater.class, "heating");

		assertThat(heating.kind()).isEqualTo(EntityKind.BINARY_SENSOR);
		assertThat(heating.valueType()).isEqualTo(Boolean.class);
		assertThat(heating.deviceClass()).isEqualTo("running");
		assertThat(heating.unit()).isNull();
	}

	@Test
	void test_describesSwitch() {

		final var enabled = model.entity(Heater.class, "enabled");

		assertThat(enabled.kind()).isEqualTo(EntityKind.SWITCH);
		assertThat(enabled.deviceClass()).isNull();
	}

	@Test
	void test_describesNumber() {

		final var target = model.entity(Heater.class, "target_temperature");

		assertThat(target.kind()).isEqualTo(EntityKind.NUMERIC);
		assertThat(target.valueType()).isEqualTo(Integer.class);
		assertThat(target.min()).isEqualTo(5.0);
		assertThat(target.max()).isEqualTo(30.0);
		assertThat(target.step()).isEqualTo(0.5);
		assertThat(target.mode()).isEqualTo("slider");
		assertThat(target.initial()).isEqualTo(21.0);
	}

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
