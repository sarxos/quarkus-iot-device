package com.github.sarxos.ha.examples.irrigation;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import io.quarkus.logging.Log;
import jakarta.annotation.Priority;
import jakarta.enterprise.inject.Reserve;
import jakarta.inject.Singleton;


/**
 * Valves that only remember and log their position. CDI uses this bean when the application has no
 * other {@link Valves}.
 */
@Singleton
@Reserve
@Priority(0)
public class ValvesSim implements Valves {

	private final Set<Zone> open = ConcurrentHashMap.newKeySet();

	@Override
	public void open(final Zone zone) {
		open.add(zone);
		Log.infof("Valve of %s opened, the water flows", zone);
	}

	@Override
	public void close(final Zone zone) {
		open.remove(zone);
		Log.infof("Valve of %s closed", zone);
	}

	/**
	 * Returns the zones whose valves are open.
	 *
	 * @return Zones that get water now
	 */
	public Set<Zone> openZones() {
		return Set.copyOf(open);
	}
}
