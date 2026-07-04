package pl.beczkochron;

import java.util.Optional;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;


/**
 * Configuration of the device and the MQTT broker.
 *
 * @author Bartosz Firyn (sarxos)
 */
@ConfigMapping(prefix = "beczkochron")
public interface BeczkochronConfig {

	Mqtt mqtt();

	Device device();

	/**
	 * @return Level in cm above which the pump turns on
	 */
	@WithDefault("80")
	int upperLevel();

	/**
	 * @return Level in cm below which the pump turns off
	 */
	@WithDefault("20")
	int lowerLevel();

	/**
	 * @return Max time in seconds the pump can run
	 */
	@WithDefault("300")
	int maxPumpTime();

	interface Mqtt {

		String host();

		@WithDefault("1883")
		int port();

		Optional<String> username();

		Optional<String> password();
	}

	interface Device {

		@WithDefault("beczkochron_01")
		String id();

		@WithDefault("Beczkochron")
		String name();
	}
}
