package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.logging.Level;
import java.util.logging.LogRecord;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.EntityAddress;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.Source;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.runtime.CommandResult;
import com.github.sarxos.ha.runtime.DeviceRegistry;
import com.github.sarxos.ha.runtime.Ticker;

import io.quarkus.test.QuarkusExtensionTest;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * A sensor that gave no value is read again on every tick, also when its own period is long. The
 * device starts on the first tick on which all its sensors have values.
 */
class InitializingRetryTest {

	private static final String INITIALIZING = "com.github.sarxos.ha.runtime.Initializing";

	private static final EntityAddress FAN = new EntityAddress("attic", "fan");

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Attic.class, Probe.class))
		.overrideConfigKey("quarkus.iot-device.tick.enabled", "false")
		.setLogRecordPredicate(record -> INITIALIZING.equals(record.getLoggerName()))
		.assertLogRecords(records -> assertThat(records)
			.filteredOn(record -> Level.WARNING.equals(record.getLevel()))
			.extracting(InitializingRetryTest::format)
			.hasSize(2)
			.allSatisfy(message -> assertThat(message).contains("attic does not start yet", "on each tick")));

	/**
	 * An attic whose slow sensors use a probe that has no value at first.
	 */
	@HaDevice(
		id = "attic",
		name = "Attic")
	static class Attic {

		@Sampling(every = "10s")
		@Sensor(name = "Temperature")
		State<Double> temperature = Source.of(Probe::inside);

		@Switch(name = "Fan")
		State<Boolean> fan;

		@Sampling(every = "5m")
		@Sensor(name = "Average")
		double average() {
			return temperature.get() / 2;
		}
	}

	/**
	 * A probe that has not measured anything yet.
	 */
	@Singleton
	static class Probe {

		volatile Double inside;

		Double inside() {
			return inside;
		}
	}

	@Inject
	DeviceRegistry registry;

	@Inject
	Ticker ticker;

	@Inject
	Attic attic;

	@Inject
	Probe probe;

	@Test
	void test_retriesOnEveryTickUntilValueComes() {

		// The first tick reads all sensors anyway, so the value must come later.

		ticker.fire();
		ticker.fire();

		assertThat(command()).isInstanceOf(CommandResult.Rejected.class);

		probe.inside = 30.0;

		// The third tick is in the period of no sensor.

		ticker.fire();

		assertThat(command()).isInstanceOf(CommandResult.Accepted.class);
		assertThat(attic.temperature.get()).isEqualTo(30);
		assertThat(attic.average()).isEqualTo(15);
	}

	private CommandResult command() {
		return registry.command(FAN, "ON", "test");
	}

	/**
	 * Fills the message of a log record with its parameters.
	 *
	 * @param record the log record
	 * @return The message as it is in the log
	 */
	private static String format(final LogRecord record) {
		return record
			.getMessage()
			.formatted(record.getParameters());
	}
}
