package com.github.sarxos.ha.deployment;

import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.util.logging.Level;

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
 * is too high for an open valve. The settings come back all together or not at all, so all entities
 * keep their initial values, also the eco mode, which no rule reads. The log gets one warning with
 * all values.
 */
class RestoreSwitchRejectedTest {

	private static final String INITIALIZING = "com.github.sarxos.ha.runtime.Initializing";

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root
			.addClasses(Tank.class, RetainedStates.class)
			.addAsResource(RetainedStates.RESTORE_CONFIG, RetainedStates.CONFIG_RESOURCE))
		.setLogRecordPredicate(record -> INITIALIZING.equals(record.getLoggerName()))
		.assertLogRecords(records -> assertThat(records)
			.filteredOn(record -> Level.WARNING.equals(record.getLevel()))
			.singleElement()
			.satisfies(record -> assertThat(record.getParameters())
				.contains("limit=70, valve=ON, eco_mode=ON")));

	/**
	 * A tank with a level limit, a valve and an eco mode. The valve may be open only while the limit
	 * is below 60.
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
	void test_restoresNoSettingWhenOneBreaksRule() {

		RetainedStates.deliver(mqtt, Tank.ID, Tank.LIMIT, "70");
		RetainedStates.deliver(mqtt, Tank.ID, Tank.VALVE, "ON");
		RetainedStates.deliver(mqtt, Tank.ID, Tank.ECO_MODE, "ON");

		await()
			.atMost(ofSeconds(5))
			.until(() -> !RetainedStates.published(mqtt, Tank.ID, Tank.ECO_MODE).isEmpty());

		tank
			.expect(Tank.LIMIT, 50.0)
			.expect(Tank.VALVE, false)
			.expect(Tank.ECO_MODE, false);
	}
}
