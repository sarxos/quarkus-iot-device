package com.github.sarxos.ha.runtime;

import java.time.Instant;

import com.github.sarxos.ha.api.TimeService;

import jakarta.annotation.Priority;
import jakarta.enterprise.inject.Reserve;
import jakarta.inject.Singleton;

/**
 * Default {@link TimeService} reading the system clock. The test kit replaces it with a clock moved
 * only by tests.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
@Reserve
@Priority(0)
public class SystemTimeService implements TimeService {

	@Override
	public Instant now() {
		return Instant.now();
	}
}
