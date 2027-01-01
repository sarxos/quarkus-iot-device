package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;
import java.util.logging.LogRecord;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.Changed;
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
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * A device whose probe gives no value does not start. It rejects commands and names the sensor, its
 * observers do not run, and it starts by itself when the probe works again. A read that fails and a
 * read that gives {@code null} are the same.
 */
class InitializingSensorTest {

	private static final String INITIALIZING = "com.github.sarxos.ha.runtime.Initializing";

	private static final EntityAddress FAN = new EntityAddress("cellar", "fan");

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(Cellar.class, Probe.class))
		.overrideConfigKey("quarkus.iot-device.tick.enabled", "false")
		.setLogRecordPredicate(record -> INITIALIZING.equals(record.getLoggerName()))
		.assertLogRecords(records -> assertThat(records)
			.filteredOn(record -> Level.WARNING.equals(record.getLevel()))
			.extracting(InitializingSensorTest::format)
			.singleElement()
			.asString()
			.contains("cellar.humidity", "cellar does not start yet"));

	/**
	 * A cellar that turns on its fan when the air is humid.
	 */
	@HaDevice(
		id = "cellar",
		name = "Cellar")
	static class Cellar {

		/**
		 * Entities that changed, in the order in which the device sees them.
		 */
		final List<String> changes = new CopyOnWriteArrayList<>();

		@Sampling(every = "1s")
		@Sensor(name = "Temperature")
		State<Double> temperature = Source.of(Probe::temperature);

		@Sampling(every = "1s")
		@Sensor(name = "Humidity")
		State<Double> humidity = Source.of(Probe::humidity);

		@Switch(name = "Fan")
		State<Boolean> fan;

		void onChange(@Observes final Changed<?> change) {

			changes.add(change.entity());

			// The change can be of the temperature. The humidity must have a value then too.

			fan.set(humidity.get() > 60);
		}
	}

	/**
	 * A probe that is disconnected at first.
	 */
	@Singleton
	static class Probe {

		volatile boolean isConnected;

		volatile Double humidity;

		double temperature() {
			return 12;
		}

		Double humidity() {

			if (!isConnected) {
				throw new IllegalStateException("The probe is disconnected");
			}

			return humidity;
		}
	}

	@Inject
	DeviceRegistry registry;

	@Inject
	Ticker ticker;

	@Inject
	Cellar cellar;

	@Inject
	Probe probe;

	@Test
	void test_startsWhenAllSensorsHaveValues() {

		assertWaits();

		ticker.fire();
		assertWaits();

		// The probe is back, but it has not measured anything yet.

		probe.isConnected = true;

		ticker.fire();
		assertWaits();

		probe.humidity = 70.0;

		ticker.fire();

		assertThat(cellar.changes).containsExactly("temperature", "fan", "humidity");
		assertThat(cellar.fan.get()).isTrue();
		assertThat(command("OFF")).isInstanceOf(CommandResult.Accepted.class);
	}

	private void assertWaits() {

		assertThat(cellar.changes).isEmpty();
		assertThat(command("ON"))
			.isInstanceOfSatisfying(CommandResult.Rejected.class, result -> assertThat(result.reason())
				.contains("The device is initializing", "cellar.humidity")
				.doesNotContain("cellar.temperature"));
	}

	private CommandResult command(final String raw) {
		return registry.command(FAN, raw, "test");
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
