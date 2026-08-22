package com.github.sarxos.ha.runtime;

import java.time.Instant;

import com.github.sarxos.ha.api.TimeService;

import io.quarkus.arc.DefaultBean;
import jakarta.inject.Singleton;

/**
 * Default {@link TimeService} reading the system clock. The test kit replaces it with a clock moved
 * only by tests.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
@DefaultBean
public class SystemTimeService implements TimeService {

	@Override
	public Instant now() {
		return Instant.now();
	}
}
