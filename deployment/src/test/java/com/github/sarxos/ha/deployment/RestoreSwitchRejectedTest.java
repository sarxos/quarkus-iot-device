package com.github.sarxos.ha.deployment;

import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.util.logging.Level;
import java.util.logging.LogRecord;

import org.eclipse.microprofile.reactive.messaging.spi.Connector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.QuarkusExtensionTest;
import io.smallrye.reactive.messaging.memory.TestingConnector;
import jakarta.inject.Inject;
import jakarta.validation.constraints.AssertTrue;


/**
 * The retained values of the tank break its rule together - the valve is ON while the level limit
 * is too high for an open valve. One more switch has a value in a wrong format. The tank restores
 * its values in parts: the number first, then each switch alone. The number and the good switch
 * come back. The valve and the switch with the wrong value keep their initial values, so the rule
 * of the tank holds after the restore.
 */
class RestoreSwitchRejectedTest {

	private static final String RESTORING = "com.github.sarxos.ha.runtime.Restoring";

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root
			.addClasses(Tank.class, RetainedStates.class)
			.addAsResource(RetainedStates.RESTORE_CONFIG, RetainedStates.CONFIG_RESOURCE))
		.setLogRecordPredicate(record -> RESTORING.equals(record.getLoggerName()))
		.assertLogRecords(records -> assertThat(records)
			.filteredOn(record -> Level.WARNING.equals(record.getLevel()))
			.extracting(LogRecord::getMessage)
			.anyMatch(message -> message.contains("rejected together"))
			.anyMatch(message -> message.contains("so these entities keep their initial values")));

	/**
	 * A tank with a level limit, a valve, an eco mode and a light. The valve may be open only while
	 * the limit is below 60.
	 */
	@HaDevice(
		id = Tank.ID,
		name = "Tank")
	static class Tank {

		/**
		 * Device identifier.
		 */
		static final String ID = "tank";

		/**
		 * Identifier of the level limit.
		 */
		static final String LIMIT = "limit";

		/**
		 * Identifier of the valve.
		 */
		static final String VALVE = "valve";

		/**
		 * Identifier of the eco mode.
		 */
		static final String ECO_MODE = "eco_mode";

		/**
		 * Identifier of the light.
		 */
		static final String LIGHT = "light";

		/**
		 * Level limit in percent. Starts at 50.
		 */
		@Numeric(
			name = "Limit",
			max = 100,
			initial = 50)
		State<Double> limit;

		/**
		 * The valve. It may be ON only while the limit is below 60.
		 */
		@Switch(name = "Valve")
		State<Boolean> valve;

		/**
		 * A setting that no rule reads.
		 */
		@Switch(name = "Eco mode")
		State<Boolean> ecoMode;

		/**
		 * A switch whose retained value has a wrong format.
		 */
		@Switch(name = "Light")
		State<Boolean> light;

		/**
		 * Checks that the valve is open only below the limit of 60. Package private, because
		 * Quarkus rejects constraints on private getters.
		 *
		 * @return True when the valve is closed or the limit is below 60
		 */
		@AssertTrue(message = "The valve may be open only while the limit is below 60.")
		boolean isValveSafe() {

			final var isOpen = Boolean.TRUE.equals(valve.get());

			if (!isOpen) {
				return true;
			}

			return limit.get() < 60;
		}
	}

	@Inject
	@Connector(TestingConnector.CONNECTOR)
	TestingConnector mqtt;

	@Inject
	DeviceProbe<Tank> tank;

	@Test
	void test_restoresInPartsWhenSwitchBreaksRule() {

		RetainedStates.deliver(mqtt, Tank.ID, Tank.LIMIT, "70");
		RetainedStates.deliver(mqtt, Tank.ID, Tank.VALVE, "ON");
		RetainedStates.deliver(mqtt, Tank.ID, Tank.LIGHT, "maybe");
		RetainedStates.deliver(mqtt, Tank.ID, Tank.ECO_MODE, "ON");

		await()
			.atMost(ofSeconds(5))
			.until(() -> Boolean.TRUE.equals(tank.get(Tank.ECO_MODE)));

		tank
			.expect(Tank.LIMIT, 70.0)
			.expect(Tank.VALVE, false)
			.expect(Tank.LIGHT, false)
			.expect(Tank.ECO_MODE, true);
	}
}
