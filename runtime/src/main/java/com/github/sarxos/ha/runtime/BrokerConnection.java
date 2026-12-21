package com.github.sarxos.ha.runtime;

import java.util.concurrent.atomic.AtomicBoolean;

import io.quarkus.logging.Log;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Tells whether the application is connected to the MQTT broker, so a page can show it. There is
 * one connection for the whole application, and all devices share it.
 * <p>
 * It says nothing about Home Assistant. The broker can work without Home Assistant, and then the
 * application is still connected.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
public class BrokerConnection {

	/**
	 * Current state. The application starts without a connection.
	 */
	private final AtomicBoolean connected = new AtomicBoolean();

	@Inject
	Event<BrokerConnectionChangedEvent> changes;

	/**
	 * Tells whether the application is connected to the broker now.
	 *
	 * @return True when it is connected
	 */
	public boolean isConnected() {
		return connected.get();
	}

	/**
	 * Takes the state from the MQTT transport, and fires an event when it is different from the last
	 * one. The transport reports a missing broker after each failed attempt to connect, and only the
	 * first report is a change. The event is asynchronous, so the caller can be an event loop.
	 *
	 * @param isConnected true when the application is connected
	 */
	public void update(final boolean isConnected) {

		final var wasConnected = connected.getAndSet(isConnected);

		if (wasConnected == isConnected) {
			return;
		}

		changes
			.fireAsync(new BrokerConnectionChangedEvent(isConnected))
			.exceptionally(BrokerConnection::onObserverFailed);
	}

	/**
	 * Logs a failure of an observer. The state itself is already changed.
	 *
	 * @param e the failure
	 * @return Always null, nobody reads the result
	 */
	private static BrokerConnectionChangedEvent onObserverFailed(final Throwable e) {

		Log.error("An observer of the connection to the MQTT broker failed", e);

		return null;
	}
}
