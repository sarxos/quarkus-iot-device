package pl.beczkochron;

import org.eclipse.paho.client.mqttv3.MqttException;

import io.quarkus.logging.Log;
import io.quarkus.runtime.StartupEvent;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Connects the device to MQTT at startup and runs its loop.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
public class BeczkochronRunner {

	@Inject
	BeczkochronConfig config;

	private Beczkochron device;

	void onStart(@Observes final StartupEvent event) {

		final var mqtt = config.mqtt();
		final var sensor = new LevelSensorSim();

		device = new Beczkochron(config, sensor);
		sensor.pumping(device::isPumping);

		try {
			device.connect(mqtt.host(), mqtt.port(), mqtt.username(), mqtt.password());
			device.publishDiscovery();
			device.publishStates();
		} catch (final MqttException e) {
			Log.errorf(e, "Cannot connect to MQTT broker %s:%d", mqtt.host(), mqtt.port());
		}
	}

	@Scheduled(every = "${beczkochron.loop-period:5s}")
	void loop() {
		if (device != null) {
			device.loop();
			device.publishStates();
		}
	}
}
