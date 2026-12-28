package com.github.sarxos.ha.runtime;

import java.util.concurrent.atomic.AtomicBoolean;

import io.quarkus.logging.Log;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;


/**
 * Indicates whether the application is connected to the MQTT broker, so a page can show it. There
 * is one connection for the whole application, and all devices share it.
 * <p>
 * It says nothing about Home Assistant. The broker can work without Home Assistant, and then the
 * application is still connected.
 */
@Singleton
public class BrokerConnection {

	/**
	 * Current state. The application starts without a connection.
	 */
	private final AtomicBoolean connected = new AtomicBoolean();

	/**
	 * True from the moment the application starts to stop. It changes only once, and never goes back.
	 */
	private final AtomicBoolean closing = new AtomicBoolean();

	@Inject
	Event<BrokerConnectionChangedEvent> changes;

	/**
	 * Indicates whether the application is connected to the broker now.
	 *
	 * @return True when it is connected
	 */
	public boolean isConnected() {
		return connected.get();
	}

	/**
	 * Indicates whether the application is stopping, so its connection to the broker is about to be
	 * closed. The connection can still be open then, see {@link #isConnected()}.
	 *
	 * @return True when the application is stopping
	 */
	public boolean isClosing() {
		return closing.get();
	}

	/**
	 * Marks the connection as about to be closed, because the application is stopping. It does not
	 * close the connection, the connector does it at the end of the stop.
	 *
	 * @return True for the first call, false when the connection is already marked
	 */
	public boolean startClosing() {
		return closing.compareAndSet(false, true);
	}

	/**
	 * Takes the state from the MQTT transport, and fires an event when it is different from the last
	 * one. The transport reports a missing broker after each failed attempt to connect, and only the
	 * first report is a change. The event is asynchronous, so the caller can be an event loop.
	 * <p>
	 * Does nothing when the application is stopping. The connector closes the connection at the
	 * very end of the stop, when the CDI container is already closed. An event cannot be fired
	 * then, and the log would show an error after each normal stop.
	 *
	 * @param isConnected true when the application is connected
	 */
	public void update(final boolean isConnected) {

		if (closing.get()) {
			return;
		}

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
