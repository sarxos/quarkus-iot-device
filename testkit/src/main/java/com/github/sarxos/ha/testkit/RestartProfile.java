package com.github.sarxos.ha.testkit;

import java.util.Map;

import io.quarkus.test.junit.QuarkusTestProfile;


/**
 * Test profile of an application that starts again after a restart. The devices wait for the
 * values that the broker retained, as they do in production. Without this profile the test kit
 * turns the restore off, so commands work at once.
 *
 * <pre>
 * &#64;QuarkusTest
 * &#64;TestProfile(RestartProfile.class)
 * class ThermostatRestartTest {
 *
 * 	&#64;Inject
 * 	DeviceProbe&lt;Thermostat&gt; probe;
 *
 * 	&#64;Test
 * 	void test_settingComesBack() {
 * 		probe
 * 			.restore(COMFORT_TEMPERATURE, "22")
 * 			.expect(COMFORT_TEMPERATURE, 22);
 * 	}
 * }
 * </pre>
 *
 * A device restores its values only once, right after the start. Thus a class with this profile
 * has one test method for each device.
 *
 * @see DeviceProbe#restore(String, String)
 */
public class RestartProfile implements QuarkusTestProfile {

	/**
	 * Sets how long the devices wait for the retained values.
	 *
	 * @return The restore window of three seconds, the default in production
	 */
	@Override
	public Map<String, String> getConfigOverrides() {
		return Map.of("quarkus.iot-device.mqtt.restore-window", "3s");
	}
}
