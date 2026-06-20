package pl.beczkochron;

import java.util.List;

import org.eclipse.paho.client.mqttv3.MqttException;

import pl.beczkochron.ws.StateMessage;
import pl.beczkochron.ws.WebSocketBroadcaster;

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

	@Inject
	WebSocketBroadcaster broadcaster;

	private Beczkochron device;

	void onStart(@Observes final StartupEvent event) {

		final var mqtt = config.mqtt();

		final var sensor = new LevelSensorSim();

		device = new Beczkochron(config, sensor);
		sensor.pumping(device::isPumping);

		device.onState((entity, state) -> broadcaster.broadcast(new StateMessage(entity.id(), state)));

		try {
			device.connect(mqtt.host(), mqtt.port(), mqtt.username(), mqtt.password());
			device.publishDiscovery();
			device.publishStates();
		} catch (final MqttException e) {
			Log.errorf(e, "Cannot connect to MQTT broker %s:%d", mqtt.host(), mqtt.port());
		}
	}

	public List<StateMessage> snapshot() {
		return device
			.entities()
			.values()
			.stream()
			.map(e -> new StateMessage(e.id(), e.state()))
			.toList();
	}

	public void command(final String entity, final String value) {
		device.command(entity, value);
	}

	@Scheduled(every = "${beczkochron.loop-period:5s}")
	void loop() {
		if (device != null) {
			device.loop();
			device.publishStates();
		}
	}
}
