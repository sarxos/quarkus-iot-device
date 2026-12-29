package com.github.sarxos.ha.examples;

import static com.github.sarxos.ha.examples.leak.LeakGuardMeta.Entities.WATER_SUPPLY;
import static com.github.sarxos.ha.examples.pump.TankPumpMeta.Entities.LEVEL;
import static com.github.sarxos.ha.examples.pump.TankPumpMeta.Entities.LOWER_LEVEL;
import static com.github.sarxos.ha.examples.pump.TankPumpMeta.Entities.MAX_PUMP_TIME;
import static com.github.sarxos.ha.examples.pump.TankPumpMeta.Entities.PUMP;
import static com.github.sarxos.ha.examples.pump.TankPumpMeta.Entities.PUMP_STATE;
import static com.github.sarxos.ha.examples.pump.TankPumpMeta.Entities.PUMP_TRIPPED;
import static com.github.sarxos.ha.examples.pump.TankPumpMeta.Entities.UPPER_LEVEL;
import static com.github.sarxos.ha.examples.thermostat.ThermostatMeta.Entities.COMFORT_TEMPERATURE;
import static com.github.sarxos.ha.examples.thermostat.ThermostatMeta.Entities.ECO_MODE;
import static com.github.sarxos.ha.examples.thermostat.ThermostatMeta.Entities.ECO_TEMPERATURE;
import static com.github.sarxos.ha.examples.thermostat.ThermostatMeta.Entities.HEATER_STATE;
import static com.github.sarxos.ha.examples.thermostat.ThermostatMeta.Entities.HYSTERESIS;
import static java.time.Duration.ofSeconds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Instant;
import java.util.Map;

import org.eclipse.microprofile.reactive.messaging.spi.Connector;
import org.junit.jupiter.api.Test;

import com.github.sarxos.ha.examples.leak.LeakGuard;
import com.github.sarxos.ha.examples.pump.Pump;
import com.github.sarxos.ha.examples.pump.TankPump;
import com.github.sarxos.ha.examples.thermostat.Thermostat;
import com.github.sarxos.ha.testkit.DeviceProbe;

import io.netty.handler.codec.mqtt.MqttProperties;
import io.netty.handler.codec.mqtt.MqttQoS;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import io.smallrye.reactive.messaging.memory.TestingConnector;
import io.smallrye.reactive.messaging.mqtt.ReceivingMqttMessageMetadata;
import io.vertx.core.buffer.Buffer;
import io.vertx.mutiny.mqtt.messages.MqttPublishMessage;
import jakarta.inject.Inject;


/**
 * The application starts again, and the broker sends the states it retained before the restart.
 * The eco mode of the thermostat is a setting, so it gets back its value. The water supply of the
 * leak guard is {@code @Transient}, so it stays closed, although the broker says it was open. The
 * pump of the tank tripped before the restart, so it stays tripped.
 */
@QuarkusTest
@TestProfile(RestartTest.Restore.class)
class RestartTest {

	/**
	 * Turns the restore from the broker on, which the test kit turns off for all other tests.
	 */
	public static class Restore implements QuarkusTestProfile {

		/**
		 * Sets a restore window, so the devices wait for the retained states.
		 *
		 * @return The restore window of three seconds, as by default in production
		 */
		@Override
		public Map<String, String> getConfigOverrides() {
			return Map.of("quarkus.iot-device.mqtt.restore-window", "3s");
		}
	}

	private static final String RESTORE_CHANNEL = "ha-restore";
	private static final int MESSAGE_ID = 0;
	private static final boolean IS_DUPLICATE = false;
	private static final boolean IS_RETAINED = true;

	@Inject
	@Connector(TestingConnector.CONNECTOR)
	TestingConnector mqtt;

	@Inject
	DeviceProbe<Thermostat> thermostat;

	@Inject
	DeviceProbe<LeakGuard> leakGuard;

	@Inject
	DeviceProbe<TankPump> tankPump;

	@Test
	void test_trippedPumpStaysTripped() {

		deliver(tankPump, UPPER_LEVEL, "80");
		deliver(tankPump, LOWER_LEVEL, "20");
		deliver(tankPump, MAX_PUMP_TIME, "10");
		deliver(tankPump, PUMP_STATE, """
			{"state":"Tripped","attributes":{"at":"2026-12-24T18:00:00Z"}}""");

		await()
			.atMost(ofSeconds(5))
			.until(() -> Boolean.TRUE.equals(tankPump.get(PUMP_TRIPPED)));

		final var at = Instant.parse("2026-12-24T18:00:00Z");

		// The tank is full, but a tripped pump does not start.

		tankPump
			.hold(LEVEL, 85.0)
			.tick()
			.expect(PUMP, false);

		assertThat(tankPump.<Pump> state()).isEqualTo(new Pump.Tripped(at));
	}

	@Test
	void test_settingComesBackAndValveStaysClosed() {

		deliver(leakGuard, WATER_SUPPLY, "ON");
		deliver(thermostat, COMFORT_TEMPERATURE, "22");
		deliver(thermostat, ECO_TEMPERATURE, "18");
		deliver(thermostat, HYSTERESIS, "0.5");
		deliver(thermostat, HEATER_STATE, "{\"state\":\"Idle\"}");
		deliver(thermostat, ECO_MODE, "ON");

		// The application takes the retained values one after the other. When the thermostat is
		// restored, the value of the water supply is already taken.

		await()
			.atMost(ofSeconds(5))
			.until(() -> Boolean.TRUE.equals(thermostat.get(ECO_MODE)));

		thermostat
			.expect(COMFORT_TEMPERATURE, 22.0)
			.expect(ECO_TEMPERATURE, 18.0);

		leakGuard.expect(WATER_SUPPLY, false);
	}

	/**
	 * Delivers a retained state, as the broker does right after the application subscribes.
	 *
	 * @param probe the probe of the device
	 * @param entityId the entity identifier
	 * @param payload the value in wire format
	 */
	private void deliver(final DeviceProbe<?> probe, final String entityId, final String payload) {

		final var deviceId = probe.deviceId();
		final var topic = String.join("/", "home", deviceId, entityId, "state");
		final var buffer = Buffer.buffer(payload);
		final var properties = new MqttProperties();
		final var message = MqttPublishMessage.create(
			MESSAGE_ID,
			MqttQoS.AT_LEAST_ONCE,
			IS_DUPLICATE,
			IS_RETAINED,
			topic,
			buffer,
			properties);
		final var metadata = new ReceivingMqttMessageMetadata(message);

		mqtt
			.<String> incoming(RESTORE_CHANNEL)
			.deliver(payload, metadata);
	}
}
