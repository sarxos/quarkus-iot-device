package com.github.sarxos.ha.runtime;

import io.quarkus.runtime.annotations.ConfigPhase;
import io.quarkus.runtime.annotations.ConfigRoot;
import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;


/**
 * Configuration of the service panel, the generic web page that lists devices and entities and
 * controls them. The build decides if the application has the panel, so a change needs a new
 * build.
 * <p>
 * The phase is build time with a value fixed at runtime, not build time only. A build time only
 * key is unknown at runtime, and {@link HaConfig} (prefix {@code ha}) stops the start with
 * "does not map to any root" when it finds such a key in {@code application.properties}.
 *
 * @author Bartosz Firyn (sarxos)
 */
@ConfigRoot(phase = ConfigPhase.BUILD_AND_RUN_TIME_FIXED)
@ConfigMapping(prefix = "ha.panel")
public interface PanelConfig {

	/**
	 * Whether a production build also has the service panel. Dev mode and tests always have it.
	 * <p>
	 * The panel changes entity values, so in production it needs a login by default, like the
	 * WebSocket endpoint it uses ({@link WebSocketConfig}). The build adds a default
	 * {@code quarkus.http.auth.permission} for the panel page, so the browser asks for the login.
	 *
	 * @return True when a production build has the panel
	 */
	@WithDefault("false")
	boolean alwaysInclude();
}
