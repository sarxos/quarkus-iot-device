package com.github.sarxos.ha.deployment.errors;

import jakarta.enterprise.inject.spi.DefinitionException;


/**
 * The configuration asks for the service panel in production, but disables the WebSocket
 * endpoint {@code /ws/device} that the panel talks over. The panel would show nothing, so the
 * build stops, and the message says which key to change.
 *
 * @author Bartosz Firyn (sarxos)
 */
@SuppressWarnings("serial")
public class PanelWithoutWebSocketException extends DefinitionException {

	/**
	 * Message with the cause and the fixes.
	 */
	private static final String MESSAGE = """
		ha.panel.always-include=true asks for the service panel, but ha.ws.enabled=false removes \
		the WebSocket endpoint /ws/device, which the panel needs. Remove ha.ws.enabled=false to \
		keep the panel, or remove ha.panel.always-include=true to run without the panel.""";

	/**
	 * Creates the exception.
	 */
	public PanelWithoutWebSocketException() {
		super(MESSAGE);
	}
}
