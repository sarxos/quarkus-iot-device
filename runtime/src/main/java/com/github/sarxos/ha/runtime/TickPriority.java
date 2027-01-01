package com.github.sarxos.ha.runtime;

import com.github.sarxos.ha.api.Tick;


/**
 * Priorities of the observers of {@link Tick} in the framework. They have the lowest numbers, so they
 * run before the observers of the application. When an observer fails, CDI skips all observers after
 * it. Code of one device must not stop the samples of all devices, so the framework goes first.
 */
public final class TickPriority {

	/**
	 * Devices that are not ready yet read their sensors, and the restore window can end. It goes
	 * first, because a failure of the code of a device that works must not stop another device from
	 * getting ready.
	 */
	public static final int DEVICES = Integer.MIN_VALUE;

	/**
	 * Entities with a source get their samples. Sensor methods can read them, so they go first.
	 */
	public static final int SAMPLING_ENTITIES = DEVICES + 1;

	/**
	 * Sensor methods get their samples.
	 */
	public static final int SAMPLING_SENSORS = SAMPLING_ENTITIES + 1;

	/**
	 * Reducers that take the time are marked for the next step.
	 */
	public static final int REDUCERS = SAMPLING_SENSORS + 1;

	/**
	 * Transports do their periodic work, for example a heartbeat.
	 */
	public static final int TRANSPORTS = REDUCERS + 1;

	private TickPriority() {
		// Constants only.
	}
}
