package com.github.sarxos.ha.examples.lamp;

import io.quarkus.logging.Log;
import jakarta.annotation.Priority;
import jakarta.enterprise.inject.Reserve;
import jakarta.inject.Singleton;


/**
 * Relay that only remembers and logs its position.
 * <p>
 * It is a reserve bean: CDI uses it only when no other {@link Relay} exists. Add a GPIO relay bean
 * to the application and it replaces this one without any other change. A reserve bean needs a
 * {@link Priority}, otherwise it is not registered at all.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
@Reserve
@Priority(0)
public class SimulatedRelay implements Relay {

	private volatile boolean closed;

	@Override
	public void close() {
		closed = true;
		Log.info("Relay closed, lamp is lit");
	}

	@Override
	public void open() {
		closed = false;
		Log.info("Relay opened, lamp is dark");
	}

	/**
	 * Tells whether the circuit is closed.
	 *
	 * @return True when the lamp is lit
	 */
	public boolean isClosed() {
		return closed;
	}
}
