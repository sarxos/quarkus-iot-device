package com.github.sarxos.ha.testkit;

import java.time.Duration;
import java.time.Instant;

import com.github.sarxos.ha.api.TimeService;

import jakarta.inject.Singleton;


/**
 * Time moved only by tests. Replaces the system time of the extension when the test kit is on
 * the class path.
 *
 * @author Bartosz Firyn (sarxos)
 */
@Singleton
public class TestTimeService implements TimeService {

	private volatile Instant now = Instant.parse("2026-01-01T00:00:00Z");

	@Override
	public Instant now() {
		return now;
	}

	/**
	 * Moves time forward.
	 *
	 * @param duration how far to move
	 */
	public void advance(final Duration duration) {
		now = now.plus(duration);
	}
}
