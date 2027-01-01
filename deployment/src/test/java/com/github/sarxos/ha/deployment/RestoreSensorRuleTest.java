package com.github.sarxos.ha.deployment;

import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;

import org.eclipse.microprofile.reactive.messaging.spi.Connector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.Changed;
import com.github.sarxos.ha.api.Computing;
import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Sampling;
import com.github.sarxos.ha.api.Sensor;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.QuarkusExtensionTest;
import io.smallrye.reactive.messaging.memory.TestingConnector;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.validation.constraints.AssertTrue;


/**
 * A restored switch breaks a rule that reads a sensor, so all settings keep their initial values. The
 * sensor uses one of these settings, so it is read again. The device never sees a rejected value,
 * nor a reading made with it.
 */
class RestoreSensorRuleTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root
			.addClasses(Tank.class, RetainedStates.class)
			.addAsResource(RetainedStates.RESTORE_CONFIG, RetainedStates.CONFIG_RESOURCE))
		.setLogRecordPredicate(record -> record.getLevel().intValue() >= Level.WARNING.intValue()
			&& record.getLoggerName().startsWith("com.github.sarxos.ha.runtime"))
		.assertLogRecords(records -> assertThat(records)
			.allSatisfy(record -> assertThat(record.getMessage()).contains("rejected")));

	/**
	 * A tank whose heater needs water above the element.
	 */
	@HaDevice(
		id = Tank.ID,
		name = "Tank")
	static class Tank {

		static final String ID = "tank";

		/**
		 * Changes in the order in which the device sees them.
		 */
		final List<String> changes = new CopyOnWriteArrayList<>();

		@Numeric(
			name = "Offset",
			max = 100,
			initial = 0)
		State<Double> offset;

		@Switch(name = "Heater")
		State<Boolean> heater;

		@Sampling(every = "1s")
		@Sensor(name = "Level")
		double level() {
			return 10 + offset.get();
		}

		@Computing
		@Sensor(name = "Volume")
		double volume() {
			return level() * 2;
		}

		/**
		 * Checks that the heater is on only under water. Package private, because Quarkus rejects
		 * constraints on private getters.
		 *
		 * @return True when the heater is off or the level is above 50
		 */
		@AssertTrue(message = "The heater needs water.")
		boolean isHeaterSafe() {
			return !heater.get() || level() > 50;
		}

		void onChange(@Observes final Changed<?> change) {
			changes.add(change.entity() + "=" + change.newValue());
		}
	}

	@Inject
	@Connector(TestingConnector.CONNECTOR)
	TestingConnector mqtt;

	@Inject
	DeviceProbe<Tank> probe;

	@Inject
	Tank tank;

	@Test
	void test_readsSensorAgainWithInitialSettings() {

		RetainedStates.deliver(mqtt, Tank.ID, "heater", "ON");
		RetainedStates.deliver(mqtt, Tank.ID, "offset", "5");

		await()
			.atMost(ofSeconds(5))
			.until(() -> !tank.changes.isEmpty());

		probe
			.expect("offset", 0.0)
			.expect("heater", false)
			.expect("level", 10.0)
			.expect("volume", 20.0);

		assertThat(tank.changes).containsExactlyInAnyOrder("level=10.0", "volume=20.0");
	}
}
