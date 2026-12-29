package com.github.sarxos.ha.deployment.websocket;

import java.util.function.BooleanSupplier;

import com.github.sarxos.ha.runtime.PanelConfig;
import com.github.sarxos.ha.runtime.WebSocketConfig;

import io.quarkus.runtime.LaunchMode;


/**
 * Checks whether the build keeps the WebSocket endpoint {@code /ws/device}. A set
 * {@code quarkus.iot-device.ws.enabled} decides for every build mode. Without it, dev mode and
 * tests have the endpoint, and a production build has it only for the service panel
 * ({@code quarkus.iot-device.panel.always-include=true}). Without the endpoint the application
 * talks only over MQTT.
 */
class IsWebSocketEnabled implements BooleanSupplier {

	/**
	 * Mode of this build, dev, test or production.
	 */
	private final LaunchMode mode;

	/**
	 * Build settings of the endpoint.
	 */
	private final WebSocketConfig wsConfig;

	/**
	 * Configuration of the service panel, which needs the endpoint.
	 */
	private final PanelConfig panel;

	/**
	 * Creates the condition. Quarkus calls this constructor and gives the arguments.
	 *
	 * @param mode the mode of this build
	 * @param wsConfig the build settings of the endpoint
	 * @param panel the configuration of the service panel
	 */
	IsWebSocketEnabled(final LaunchMode mode, final WebSocketConfig wsConfig, final PanelConfig panel) {
		this.mode = mode;
		this.wsConfig = wsConfig;
		this.panel = panel;
	}

	/**
	 * Checks whether the build keeps the endpoint.
	 *
	 * @return The value of {@code quarkus.iot-device.ws.enabled} when set, otherwise true in dev
	 * mode and tests, and in production for the service panel
	 */
	@Override
	public boolean getAsBoolean() {

		final var enabled = wsConfig.enabled();

		if (enabled.isPresent()) {
			return enabled.get();
		}

		final var devOrTest = mode.isDevOrTest();

		if (devOrTest) {
			return true;
		}

		return panel.alwaysInclude();
	}
}
