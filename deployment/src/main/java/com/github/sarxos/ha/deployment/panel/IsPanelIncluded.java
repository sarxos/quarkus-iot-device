package com.github.sarxos.ha.deployment.panel;

import java.util.function.BooleanSupplier;

import com.github.sarxos.ha.runtime.PanelConfig;

import io.quarkus.runtime.LaunchMode;


/**
 * Tells whether the build adds the service panel. Dev mode and tests always have it. A production
 * build has it only with {@code ha.panel.always-include=true}, because the panel changes entity
 * values without a login.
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
	 * Creates the condition. Quarkus calls this constructor and gives the arguments.
	 *
	 * @param mode the mode of this build
	 * @param config the configuration of the panel
	 */
	IsPanelIncluded(final LaunchMode mode, final PanelConfig config) {
		this.mode = mode;
		this.config = config;
	}

	/**
	 * Tells whether the build adds the panel.
	 *
	 * @return True in dev mode and tests, and in production when the configuration asks for it
	 */
	@Override
	public boolean getAsBoolean() {

		final var devOrTest = mode.isDevOrTest();

		if (devOrTest) {
			return true;
		}

		return config.alwaysInclude();
	}
}
