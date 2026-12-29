package com.github.sarxos.ha.runtime;

import java.util.Optional;

import io.quarkus.runtime.annotations.ConfigPhase;
import io.quarkus.runtime.annotations.ConfigRoot;
import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;


/**
 * Settings of the WebSocket endpoint {@code /ws/device}, which browser pages use to see and control
 * devices - the service panel and pages of the application. The build decides if the application
 * has the endpoint and if it needs a login, so a change needs a new build. Who may open it is set
 * at runtime ({@link AccessConfig}, {@code quarkus.iot-device.access}).
 * <p>
 * Dev mode and tests have the endpoint by default, without a login. A production build has it only
 * when a page needs it, and then a login is necessary by default. So the endpoint is never open by
 * accident.
 * <p>
 * The phase is build time with a value fixed at runtime. The build uses the values, and the running
 * application reads them too, for example to know whether a handshake needs a login. The runtime
 * settings have their own prefix {@code quarkus.iot-device.access}, because Quarkus refuses a
 * runtime key under a prefix that a build time root owns.
 */
@ConfigRoot(phase = ConfigPhase.BUILD_AND_RUN_TIME_FIXED)
@ConfigMapping(prefix = "quarkus.iot-device.ws")
public interface WebSocketConfig {

	/**
	 * Whether the application has the endpoint.
	 * <ul>
	 * <li>Not set - dev mode and tests have it, a production build has it only for the service
	 * panel ({@code quarkus.iot-device.panel.always-include=true}).</li>
	 * <li>True - every build has it, for example for a page of the application in
	 * {@code META-INF/resources} that shows a device in production.</li>
	 * <li>False - no build has it, the application talks only over MQTT. The service panel is then
	 * not there too, and {@code quarkus.iot-device.panel.always-include=true} stops the build.</li>
	 * </ul>
	 *
	 * @return True or false when set, empty for the default of the build mode
	 */
	Optional<Boolean> enabled();

	/**
	 * Whether the endpoint and the service panel in production work without a login, for example
	 * in a trusted home network. The endpoint still checks the {@code Origin} of a browser. When
	 * false, a production build with the endpoint needs a login extension, for example
	 * {@code quarkus-elytron-security-properties-file}, or {@code quarkus-oidc} with
	 * {@code quarkus.oidc.application-type=web-app}, or the build stops.
	 *
	 * @return True to allow anonymous users in production
	 */
	@WithDefault("false")
	boolean allowAnonymous();
}
