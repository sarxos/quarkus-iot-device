package com.github.sarxos.ha.deployment.panel;

import java.util.function.BooleanSupplier;

import org.apache.commons.lang3.BooleanUtils;

import com.github.sarxos.ha.runtime.PanelConfig;
import com.github.sarxos.ha.runtime.WebSocketConfig;

import io.quarkus.runtime.LaunchMode;


/**
 * Tells whether the build adds the service panel. Dev mode and tests have it. A production build
 * has it only with {@code ha.panel.always-include=true}, because the panel changes entity values.
 * The panel talks over the WebSocket endpoint, so with {@code ha.ws.enabled=false} no build has it.
 *
 * @author Bartosz Firyn (sarxos)
 */
class IsPanelIncluded implements BooleanSupplier {

	/**
	 * Mode of this build, dev, test or production.
	 */
	private final LaunchMode mode;

	/**
	 * Configuration of the panel, fixed at build time.
	 */
	private final PanelConfig config;

	/**
	 * Build settings of the WebSocket endpoint, which the panel needs.
	 */
	private final WebSocketConfig wsConfig;

	/**
	 * Creates the condition. Quarkus calls this constructor and gives the arguments.
	 *
	 * @param mode the mode of this build
	 * @param config the configuration of the panel
	 * @param wsConfig the build settings of the WebSocket endpoint
	 */
	IsPanelIncluded(final LaunchMode mode, final PanelConfig config, final WebSocketConfig wsConfig) {
		this.mode = mode;
		this.config = config;
		this.wsConfig = wsConfig;
	}

	/**
	 * Tells whether the build adds the panel.
	 *
	 * @return True in dev mode and tests, and in production when the configuration asks for it,
	 *         false when the WebSocket endpoint is disabled
	 */
	@Override
	public boolean getAsBoolean() {

		final var isWsDisabled = wsConfig
			.enabled()
			.filter(BooleanUtils::isFalse)
			.isPresent();

		if (isWsDisabled) {
			return false;
		}

		final var devOrTest = mode.isDevOrTest();

		if (devOrTest) {
			return true;
		}

		return config.alwaysInclude();
	}
}
