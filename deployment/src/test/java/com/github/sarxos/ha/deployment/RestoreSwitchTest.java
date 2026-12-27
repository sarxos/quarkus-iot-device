package com.github.sarxos.ha.deployment;

import static java.time.Duration.ofSeconds;
import static org.awaitility.Awaitility.await;

import org.eclipse.microprofile.reactive.messaging.spi.Connector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.github.sarxos.ha.api.HaDevice;
import com.github.sarxos.ha.api.Numeric;
import com.github.sarxos.ha.api.Reducer;
import com.github.sarxos.ha.api.Reducer.When;
import com.github.sarxos.ha.api.State;
import com.github.sarxos.ha.api.Switch;
import com.github.sarxos.ha.api.Transient;
import com.github.sarxos.ha.deployment.testdevice.TestLamp;
import com.github.sarxos.ha.testkit.DeviceProbe;

import io.quarkus.test.QuarkusExtensionTest;
import io.smallrye.reactive.messaging.memory.TestingConnector;
import jakarta.inject.Inject;


/**
 * A setting switch gets back its value from before the restart, like a number. The broker also has
 * retained states for a switch with {@code @Transient} and a switch with {@code @When}, but both
 * keep their initial values. The restore of the heater waits for the setting switch and for the
 * state of its reducer, and does not wait for the other two switches.
 */
class RestoreSwitchTest {

	@RegisterExtension
	static final QuarkusExtensionTest TEST = new QuarkusExtensionTest()
		.withApplicationRoot(root -> root
			.addClasses(
				Heater.class,
				Mode.class,
				Mode.Idle.class,
				Mode.Heating.class,
				TestLamp.class,
				RetainedStates.class)
			.addAsResource(RetainedStates.RESTORE_CONFIG, RetainedStates.CONFIG_RESOURCE));

	/**
	 * A heater with every kind of switch. Its reducer keeps the state as it is, so the state
	 * changes only when a command on the heating switch asks for it.
	 */
	@HaDevice(
		id = Heater.ID,
		name = "Heater")
	static class Heater {

		/**
		 * Device identifier.
		 */
		static final String ID = "heater";

		/**
		 * Identifier of the eco mode switch.
		 */
		static final String ECO_MODE = "eco_mode";

		/**
		 * Identifier of the relay switch.
		 */
		static final String RELAY = "relay";

		/**
		 * Identifier of the heating switch.
		 */
		static final String HEATING = "heating";

		/**
		 * Identifier of the power level.
		 */
		static final String LEVEL = "level";

		/**
		 * Identifier of the reducer state.
		 */
		static final String MODE = "mode";

		/**
		 * A setting, persistent by default. It starts OFF.
		 */
		@Switch(name = "Eco mode")
		State<Boolean> ecoMode;

		/**
		 * A switch that drives hardware, so it starts OFF after each restart.
		 */
		@Transient
		@Switch(name = "Relay")
		State<Boolean> relay;

		/**
		 * A projection of the reducer state. It is ON in {@link Mode.Heating}.
		 */
		@Switch(name = "Heating")
		@When(Mode.Heating.class)
		State<Boolean> heating;

		/**
		 * Power level in percent. Starts at 50.
		 */
		@Numeric(
			name = "Level",
			max = 100,
			initial = 50)
		State<Double> level;

		/**
		 * Keeps the state as it is.
		 *
		 * @param mode the current state
		 * @return The same state
		 */
		@Reducer(
			name = "Mode",
			initial = Mode.Idle.class)
		Mode mode(final Mode mode) {
			return mode;
		}
	}

	/**
	 * State of the reducer of the heater.
	 */
	sealed interface Mode {

		/**
		 * The heater waits.
		 */
		record Idle() implements Mode {}

		/**
		 * The heater heats.
		 */
		record Heating() implements Mode {}
	}

	@Inject
	@Connector(TestingConnector.CONNECTOR)
	TestingConnector mqtt;

	@Inject
	DeviceProbe<Heater> heater;

	@Inject
	DeviceProbe<TestLamp> lamp;

	@Test
	void test_settingSwitchComesBackAfterRestart() {

		RetainedStates.deliver(mqtt, Heater.ID, Heater.RELAY, "ON");
		RetainedStates.deliver(mqtt, Heater.ID, Heater.HEATING, "ON");
		RetainedStates.deliver(mqtt, Heater.ID, Heater.LEVEL, "70");
		RetainedStates.deliver(mqtt, TestLamp.ID, TestLamp.BRIGHTNESS, "80");

		// The application takes the retained values one after the other. When the lamp is
		// restored, the values of the heater are already taken.

		await()
			.atMost(ofSeconds(5))
			.until(() -> lamp.<Double> get(TestLamp.BRIGHTNESS) == 80.0);

		// The heater still waits for the eco mode and for its mode, so it has not restored the
		// level yet.

		heater.expect(Heater.LEVEL, 50.0);

		RetainedStates.deliver(mqtt, Heater.ID, Heater.ECO_MODE, "ON");
		RetainedStates.deliver(mqtt, Heater.ID, Heater.MODE, "{\"state\":\"Idle\"}");

		await()
			.atMost(ofSeconds(5))
			.until(() -> heater.<Boolean> get(Heater.ECO_MODE));

		heater
			.expect(Heater.LEVEL, 70.0)
			.expect(Heater.RELAY, false)
			.expect(Heater.HEATING, false)
			.expectState(Mode.Idle.class);
	}
}
