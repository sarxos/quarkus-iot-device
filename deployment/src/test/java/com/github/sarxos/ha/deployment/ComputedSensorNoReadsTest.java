package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.logging.Level;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.Computing;
import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.runtime.ComputedSensorEvaluator;
import com.github.sarxos.ha.runtime.DeviceRegistry;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.inject.Inject;


/**
 * A computed sensor that reads no entity never changes, so the framework warns about it once. A
 * sensor that reads an entity, or a sensor that fails, gets no such warning.
 *
 * @author Bartosz Firyn (sarxos)
 */
class ComputedSensorNoReadsTest {

	private static final EntityAddress VERSION = new EntityAddress("gauge", "version");

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Gauge.class))
		.setLogRecordPredicate(record -> ComputedSensorEvaluator.class
			.getName()
			.equals(record.getLoggerName()))
		.assertLogRecords(records -> assertThat(records)
			.filteredOn(record -> record
				.getMessage()
				.contains("read no entity"))
			.singleElement()
			.satisfies(record -> {
				assertThat(record.getLevel()).isEqualTo(Level.WARNING);
				assertThat(record.getMessage()).contains("Computed sensor gauge.version read no entity");
			}));

	/**
	 * A gauge with a pressure. It has three computed sensors. The version reads no entity, so it
	 * never changes. The doubled pressure reads the pressure. The broken sensor fails before it
	 * reads anything.
	 */
	@HaDevice(
		id = "gauge",
		name = "Gauge")
	static class Gauge {

		/**
		 * The pressure. Home Assistant can change it. Starts at 10.
		 */
		@Numeric(
			name = "Pressure",
			initial = 10)
		State<Double> pressure;

		/**
		 * The version of the gauge. A constant, the method reads no entity.
		 *
		 * @return Always "1.0"
		 */
		@Computing
		@Sensor(name = "Version")
		String version() {
			return "1.0";
		}

		/**
		 * The pressure multiplied by 2. Reads the pressure.
		 *
		 * @return Two times the pressure
		 */
		@Computing
		@Sensor(name = "Doubled")
		double doubled() {
			return pressure.get() * 2;
		}

		/**
		 * Always fails, before it reads any entity.
		 *
		 * @return Never returns
		 */
		@Computing
		@Sensor(name = "Broken")
		String broken() {
			throw new IllegalStateException("The broken sensor always fails");
		}
	}

	@Inject
	DeviceRegistry registry;

	@Test
	void test_keepsValueOfSensorWithoutReads() {

		// The sensor has a value. Only the warning tells that it never changes.

		assertThat(value(VERSION)).isEqualTo("1.0");
	}

	private Object value(final EntityAddress address) {
		return registry
			.findEntity(address)
			.orElseThrow()
			.get();
	}
}
