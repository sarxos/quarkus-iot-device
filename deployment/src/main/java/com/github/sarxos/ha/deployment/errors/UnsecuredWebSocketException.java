package com.github.sarxos.ha.deployment.errors;

import jakarta.enterprise.inject.spi.DefinitionException;


/**
 * A production build has the WebSocket endpoint {@code /ws/device}, which controls devices, but
 * no way to log in. The endpoint needs a login by default, so the application would refuse every
 * browser. The build stops instead, and the message says how to fix it.
 */
@SuppressWarnings("serial")
public class UnsecuredWebSocketException extends DefinitionException {

	/**
	 * Message with the cause and the fixes.
	 */
	private static final String MESSAGE = """
		The production build has the WebSocket endpoint /ws/device (quarkus.iot-device.ws.enabled \
		or quarkus.iot-device.panel.always-include), which controls devices, but the application \
		has no login. Add a login extension, for example quarkus-elytron-security-properties-file \
		with quarkus.http.auth.basic=true, or quarkus-oidc with \
		quarkus.oidc.application-type=web-app. In a trusted network set \
		quarkus.iot-device.ws.allow-anonymous=true to open the endpoint without a login.""";

	/**
	 * Creates the exception.
	 */
	public UnsecuredWebSocketException() {
		super(MESSAGE);
	}
}
