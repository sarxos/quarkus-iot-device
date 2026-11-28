package com.github.sarxos.ha.deployment;

import static com.github.sarxos.ha.api.SensorDeviceClass.TEMPERATURE;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.Entity;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.runtime.DeviceRegistry;
import com.github.sarxos.ha.runtime.EntityState;

import io.quarkus.runtime.Startup;
import io.quarkus.test.QuarkusExtensionTest;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * A valid model passes every check, and the application starts with its entities. A number without
 * a declared initial value takes it from the configuration, so its default initial value outside
 * the range does not fail the build.
 */
class ValidModelTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Heater.class, HeaterController.class))
		.overrideConfigKey("ha.entities.power.initial", "15");

	@Inject
	DeviceRegistry registry;

	@Inject
	Heater heater;

	@Test
	void test_registersEntitiesOfValidDevice() {

		final var ids = registry
			.entities("heater")
			.stream()
			.map(EntityState::id)
			.sorted()
			.toList();

		assertEquals(List.of("power", "target", "temperature"), ids);
	}

	@Test
	void test_takesInitialValueFromConfiguration() {

		final var power = heater.power.get();

		assertEquals(15.0, power);
	}

	@Startup
	@Singleton
	@HaDevice(name = "Heater")
	static class Heater {

		@Sensor(
			name = "Temperature",
			unit = "°C",
			deviceClass = TEMPERATURE)
		State<Double> temperature;

		@Numeric(
			name = "Target",
			min = 5,
			max = 30,
			initial = 21)
		State<Double> target;

		@Numeric(
			name = "Power",
			min = 10,
			max = 20)
		State<Double> power;
	}

	@Singleton
	static class HeaterController {

		void onTarget(@Observes @Entity("target") final Changed<Double> change) {
			// Nothing to do, the observer only has to pass the checks.
		}
	}
}
