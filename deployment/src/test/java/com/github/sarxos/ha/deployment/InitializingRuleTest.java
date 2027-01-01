package com.github.sarxos.ha.deployment;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.logging.Level;
import java.util.logging.LogRecord;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.BinarySensor;
import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.Entity;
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
import jakarta.validation.constraints.AssertTrue;


/**
 * A broken rule does not stop the start of a device. A reading can break a rule together with an
 * initial value, and only a device that works can react to it. The log gets one warning, and a
 * command still takes effect only when its result keeps the rule.
 */
class InitializingRuleTest {

	private static final String INITIALIZING = "com.github.sarxos.ha.runtime.Initializing";

	private static final EntityAddress HEATER = new EntityAddress("boiler", "heater");

	private static final EntityAddress HATCH = new EntityAddress("shaft", "hatch");

	private static final EntityAddress LIGHT = new EntityAddress("shaft", "light");

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root.addClasses(
			Garage.class,
			Boiler.class,
			Shaft.class,
			Probe.class))
		.overrideConfigKey("quarkus.iot-device.tick.enabled", "false")
		.setLogRecordPredicate(record -> INITIALIZING.equals(record.getLoggerName()))
		.assertLogRecords(records -> assertThat(records)
			.filteredOn(record -> Level.WARNING.intValue() <= record.getLevel().intValue())
			.extracting(InitializingRuleTest::format)
			.satisfiesExactlyInAnyOrder(
				message -> assertThat(message).contains("Device garage starts", "Gas needs the fan."),
				message -> assertThat(message).contains("Device boiler starts", "The boiler has no water."),
				message -> assertThat(message).contains("Device shaft starts", "Gas needs an open hatch.")));

	/**
	 * A garage that turns on its fan when there is gas.
	 */
	@HaDevice(
		id = "garage",
		name = "Garage")
	static class Garage {

		@Sampling(every = "1s")
		@BinarySensor(name = "Gas")
		State<Boolean> gas = Source.of(Probe::gas);

		@Switch(name = "Fan")
		State<Boolean> fan;

		/**
		 * Checks that the fan works when there is gas. Package private, because Quarkus rejects
		 * constraints on private getters.
		 *
		 * @return True when there is no gas or the fan is on
		 */
		@AssertTrue(message = "Gas needs the fan.")
		boolean isVentilated() {
			return !gas.get() || fan.get();
		}

		void onGas(@Observes @Entity("gas") final Changed<Boolean> change) {
			fan.set(change.newValue());
		}
	}

	/**
	 * A boiler that needs water.
	 */
	@HaDevice(
		id = "boiler",
		name = "Boiler")
	static class Boiler {

		@Sampling(every = "1s")
		@Sensor(name = "Water")
		State<Double> water = Source.of(Probe::water);

		@Switch(name = "Heater")
		State<Boolean> heater;

		@AssertTrue(message = "The boiler has no water.")
		boolean isFilled() {
			return water.get() > 0;
		}
	}

	/**
	 * A shaft that a human must open when there is gas.
	 */
	@HaDevice(
		id = "shaft",
		name = "Shaft")
	static class Shaft {

		@Sampling(every = "1s")
		@BinarySensor(name = "Methane")
		State<Boolean> methane = Source.of(Probe::gas);

		@Switch(name = "Hatch")
		State<Boolean> hatch;

		@Switch(name = "Light")
		State<Boolean> light;

		@AssertTrue(message = "Gas needs an open hatch.")
		boolean isOpen() {
			return !methane.get() || hatch.get();
		}
	}

	/**
	 * A probe that finds gas and no water.
	 */
	@Singleton
	static class Probe {

		volatile double water;

		boolean gas() {
			return true;
		}

		double water() {
			return water;
		}
	}

	@Inject
	DeviceRegistry registry;

	@Inject
	Ticker ticker;

	@Inject
	Garage garage;

	@Inject
	Probe probe;

	@Test
	void test_observerFixesBrokenRule() {

		// No tick came yet. The first change of the gas sensor called the observer.

		assertThat(garage.gas.get()).isTrue();
		assertThat(garage.fan.get()).isTrue();
	}

	@Test
	void test_acceptsCommandThatFixesBrokenRule() {
		assertRejected(LIGHT, "Gas needs an open hatch.");
		assertThat(command(HATCH)).isInstanceOf(CommandResult.Accepted.class);
		assertThat(command(LIGHT)).isInstanceOf(CommandResult.Accepted.class);
	}

	@Test
	void test_acceptsCommandWhenReadingFixesBrokenRule() {

		assertRejected(HEATER, "The boiler has no water.");

		probe.water = 50;

		ticker.fire();

		assertThat(command(HEATER)).isInstanceOf(CommandResult.Accepted.class);
	}

	private void assertRejected(final EntityAddress address, final String reason) {
		assertThat(command(address))
			.isInstanceOfSatisfying(CommandResult.Rejected.class, result -> assertThat(result.reason())
				.contains(reason)
				.doesNotContain("initializing"));
	}

	private CommandResult command(final EntityAddress address) {
		return registry.command(address, "ON", "test");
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
