package pl.beczkochron;

import org.eclipse.paho.client.mqttv3.MqttException;

import io.quarkus.logging.Log;
import io.quarkus.runtime.StartupEvent;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Singleton;


/**
 * Connects the device to MQTT at startup and runs its loop.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
public class BeczkochronRunner {

	// TODO move to application.properties
	private static final String MQTT_HOST = "192.168.1.100";
	private static final int MQTT_PORT = 1883;

	private final Beczkochron device = new Beczkochron("beczkochron_01", "Beczkochron", new LevelSensorSim());

	void onStart(@Observes final StartupEvent event) {
		try {
			device.connect(MQTT_HOST, MQTT_PORT);
			device.publishDiscovery();
			device.publishStates();
		} catch (final MqttException e) {
			Log.errorf(e, "Cannot connect to MQTT broker %s:%d", MQTT_HOST, MQTT_PORT);
		}
	}

	@Scheduled(every = "5s")
	void loop() {
		device.loop();
		device.publishStates();
	}
}
