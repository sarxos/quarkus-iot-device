package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.logging.Level;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.Computing;
import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.Source;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.runtime.CommandResult;
import com.github.sarxos.ha.runtime.DeviceRegistry;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * A device reads its fields with a source first, then its sampling methods, and computes the rest at
 * the end. So a sampling method can use a field, and it works at the first try, without a warning.
 */
class InitializingOrderTest {

	private static final String INITIALIZING = "com.github.sarxos.ha.runtime.Initializing";

	private static final EntityAddress LAMP = new EntityAddress("garden", "lamp");

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Garden.class, Probe.class))
		.overrideConfigKey("quarkus.iot-device.tick.enabled", "false")
		.setLogRecordPredicate(record -> INITIALIZING.equals(record.getLoggerName()))
		.assertLogRecords(records -> assertThat(records)
			.filteredOn(record -> Level.WARNING.equals(record.getLevel()))
			.isEmpty());

	/**
	 * A garden whose sampling method uses a field with a source.
	 */
	@HaDevice(
		id = "garden",
		name = "Garden")
	static class Garden {

		@Sampling(every = "5m")
		@Sensor(name = "Temperature")
		State<Double> temperature = Source.of(Probe::outside);

		@Switch(name = "Lamp")
		State<Boolean> lamp;

		@Sampling(every = "5m")
		@Sensor(name = "Heat index")
		double heatIndex() {
			return temperature.get() * 2;
		}

		@Computing
		@Sensor(name = "Comfort")
		double comfort() {
			return heatIndex() + 1;
		}
	}

	/**
	 * A probe that always works.
	 */
	@Singleton
	static class Probe {

		double outside() {
			return 10;
		}
	}

	@Inject
	DeviceRegistry registry;

	@Inject
	Garden garden;

	@Test
	void test_readsFieldsBeforeMethods() {

		// No tick came yet.

		assertThat(command()).isInstanceOf(CommandResult.Accepted.class);
		assertThat(garden.heatIndex()).isEqualTo(20);
		assertThat(garden.comfort()).isEqualTo(21);
	}

	private CommandResult command() {
		return registry.command(LAMP, "ON", "test");
	}
}
