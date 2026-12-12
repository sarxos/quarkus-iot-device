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

	/**
	 * The time when a test starts. The monotonic time counts from it.
	 */
	private static final Instant START = Instant.parse("2026-01-01T00:00:00Z");

	private volatile Instant now = START;

	@Override
	public Instant now() {
		return now;
	}

	/**
	 * Returns the time since {@link #START} in nanoseconds. It moves only with
	 * {@link #advance(Duration)}, together with {@link #now()}.
	 *
	 * @return Monotonic time in nanoseconds
	 */
	@Override
	public long nanoTime() {

		final var elapsed = Duration.between(START, now);

		return elapsed.toNanos();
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
