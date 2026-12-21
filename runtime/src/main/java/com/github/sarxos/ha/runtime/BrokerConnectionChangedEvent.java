package com.github.sarxos.ha.runtime;

/**
 * Event - the application connected to the MQTT broker, or lost the connection to it.
 * <p>
 * Fired asynchronously by {@link BrokerConnection}, so two events that come one after another can
 * reach an observer in the opposite order. An observer that needs the state of this moment reads it
 * from {@link BrokerConnection#isConnected()}.
 *
 * @param isConnected true when the application connected, false when it lost the connection
 * @author Bartosz Firyn (sarxos)
 */
public record BrokerConnectionChangedEvent(boolean isConnected) {}
